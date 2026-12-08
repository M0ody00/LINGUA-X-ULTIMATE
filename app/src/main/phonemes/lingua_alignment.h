#ifndef LINGUA_ALIGNMENT_H
#define LINGUA_ALIGNMENT_H
#include <stddef.h>
#include <stdint.h>
#define LINGUA_MAX_PHONES 128
#define LINGUA_MAX_PCM_SAMPLES (16000 * 10)
typedef struct {
    char word[48];
    char phone[12];
    int start_ms;
    int duration_ms;
} lingua_phone;
enum {
    LX_BAD_INPUT = -1,
    LX_NO_SPEECH = -2,
    LX_MODEL_MISSING = -3,
    LX_UNKNOWN_WORD = -4,
    LX_NO_ALIGNMENT = -5
};
int lingua_align(const char *hmm, const char *dictionary, const char *text,
                 const int16_t *pcm, size_t samples, lingua_phone out[LINGUA_MAX_PHONES]);
#endif
