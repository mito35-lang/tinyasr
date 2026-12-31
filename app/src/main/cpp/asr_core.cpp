#include "asr_core.h"
#include "tinyasr.h"
#include "tinylid.h"

#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <iterator>
#include <memory>
#include <stdexcept>
#include <vector>

namespace {

std::vector<uint8_t> readBytes(const char *path) {
    std::ifstream in(path, std::ios::binary);
    if (!in) throw std::runtime_error(std::string("Cannot open ") + path);
    return std::vector<uint8_t>(std::istreambuf_iterator<char>(in), std::istreambuf_iterator<char>());
}

std::vector<float> readPcm(const char *path) {
    std::vector<uint8_t> raw = readBytes(path);
    std::vector<float> out(raw.size() / 2);
    for (size_t i = 0; i < out.size(); i++) {
        auto v = static_cast<int16_t>(raw[2 * i] | (raw[2 * i + 1] << 8));
        out[i] = v / 32768.0f;
    }
    if (out.empty()) throw std::runtime_error("Audio is empty");
    return out;
}

} // namespace

std::string detectLanguage(const char *lidPath, const char *vadPath, const char *pcmPath,
                           const char *candidates) {
    std::vector<uint8_t> model = readBytes(lidPath);
    std::vector<uint8_t> vad = readBytes(vadPath);
    std::unique_ptr<TinylidModel, void (*)(TinylidModel *)> lid(
            tinylid_load(model.data(), model.size()), tinylid_free);
    if (!lid) throw std::runtime_error("Bad tinylid model");
    if (tinylid_set_vad(lid.get(), vad.data(), vad.size()) != 0) throw std::runtime_error("Bad VAD model");

    std::vector<float> pcm = readPcm(pcmPath);
    size_t n = std::min<size_t>(pcm.size(), 60 * 16000);
    char lang[32] = {0};
    if (tinylid_detect(lid.get(), pcm.data(), n, candidates, lang, sizeof lang, nullptr) != 1) {
        throw std::runtime_error("No speech found");
    }
    return lang;
}

std::string transcribeFile(const char *asrPath, const char *vadPath, const char *pcmPath,
                           const char *lang, int threads) {
    char err[512] = {0};
    std::unique_ptr<tinyasr_models, void (*)(tinyasr_models *)> models(
            tinyasr_load_file(asrPath, vadPath, err, sizeof err), tinyasr_free);
    if (!models) throw std::runtime_error(std::string("Model load failed: ") + err);
    tinyasr_set_threads(models.get(), threads);

    std::unique_ptr<tinyasr_file, void (*)(tinyasr_file *)> file(
            tinyasr_file_new(models.get(), lang, 0, err, sizeof err), tinyasr_file_free);
    if (!file) throw std::runtime_error(std::string("Recognizer failed: ") + err);

    std::vector<float> pcm = readPcm(pcmPath);
    std::string json = "[";
    auto drain = [&]() {
        while (const char *pieces = tinyasr_file_next(file.get())) {
            if (json.size() > 1) json += ',';
            json += pieces;
        }
    };
    for (size_t i = 0; i < pcm.size(); i += 16000) {
        tinyasr_file_push(file.get(), pcm.data() + i, std::min<size_t>(16000, pcm.size() - i));
        drain();
    }
    tinyasr_file_finish(file.get());
    drain();
    return json + "]";
}
