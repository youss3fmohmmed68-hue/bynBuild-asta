#pragma once

#if defined(__ANDROID__)
#include <android/log.h>
#define ASTA_LOG_TAG "ASTA_ENGINE"
#define ASTA_LOGV(...) __android_log_print(ANDROID_LOG_VERBOSE, ASTA_LOG_TAG, __VA_ARGS__)
#define ASTA_LOGD(...) __android_log_print(ANDROID_LOG_DEBUG,   ASTA_LOG_TAG, __VA_ARGS__)
#define ASTA_LOGI(...) __android_log_print(ANDROID_LOG_INFO,    ASTA_LOG_TAG, __VA_ARGS__)
#define ASTA_LOGW(...) __android_log_print(ANDROID_LOG_WARN,    ASTA_LOG_TAG, __VA_ARGS__)
#define ASTA_LOGE(...) __android_log_print(ANDROID_LOG_ERROR,   ASTA_LOG_TAG, __VA_ARGS__)
#else
#include <cstdio>
#define ASTA_LOGV(...) do { std::printf("[V][ASTA] " __VA_ARGS__); std::printf("\n"); } while (0)
#define ASTA_LOGD(...) do { std::printf("[D][ASTA] " __VA_ARGS__); std::printf("\n"); } while (0)
#define ASTA_LOGI(...) do { std::printf("[I][ASTA] " __VA_ARGS__); std::printf("\n"); } while (0)
#define ASTA_LOGW(...) do { std::printf("[W][ASTA] " __VA_ARGS__); std::printf("\n"); } while (0)
#define ASTA_LOGE(...) do { std::fprintf(stderr, "[E][ASTA] " __VA_ARGS__); std::fprintf(stderr, "\n"); } while (0)
#endif
