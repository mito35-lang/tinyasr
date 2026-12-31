#pragma once
#include <string>

// pcmPath: 16 kHz, mono, signed 16-bit little-endian.
// Both functions throw std::runtime_error with a readable message.
std::string detectLanguage(const char *lidPath, const char *vadPath, const char *pcmPath,
                           const char *candidates);
std::string transcribeFile(const char *asrPath, const char *vadPath, const char *pcmPath,
                           const char *lang, int threads);
