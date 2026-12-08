#include "lingua_alignment.h"
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int main(int argc, char **argv) {
    assert(argc == 4);
    enum { LEAD = 5120 };
    int16_t *audio = calloc(LINGUA_MAX_PCM_SAMPLES, sizeof(*audio));
    int16_t *shift = calloc(LINGUA_MAX_PCM_SAMPLES, sizeof(*shift));
    assert(audio && shift);
    FILE *fixture = fopen(argv[3], "rb");
    assert(fixture);
    size_t n = fread(audio, sizeof(*audio), LINGUA_MAX_PCM_SAMPLES - LEAD, fixture);
    fclose(fixture);
    assert(n > 4800);
    lingua_phone first[LINGUA_MAX_PHONES], second[LINGUA_MAX_PHONES];
    const char *expected = "go forward ten meters";
    const int a = lingua_align(argv[1], argv[2], expected, audio, n, first);
    assert(a >= 10);
    assert(strcmp(first[0].word, "go") == 0 && strcmp(first[0].phone, "G") == 0);
    assert(strcmp(first[a-1].word, "meters") == 0 && strcmp(first[a-1].phone, "Z") == 0);
    for (int i = 0; i < a; i++) {
        assert(first[i].duration_ms > 0);
        if (i) assert(first[i-1].start_ms + first[i-1].duration_ms <= first[i].start_ms);
    }
    assert(lingua_align(argv[1], argv[2], expected, shift, n, second) == LX_NO_SPEECH);
    assert(lingua_align(argv[1], argv[2], "zqxqz", audio, n, second) == LX_UNKNOWN_WORD);
    assert(lingua_align(argv[1], argv[2], "go  forward", audio, n, second) == LX_BAD_INPUT);
    memcpy(shift+LEAD, audio, n * sizeof(*audio));
    const int b = lingua_align(argv[1], argv[2], expected, shift, n+LEAD, second);
    assert(a == b);
    const int delayed = second[0].start_ms - first[0].start_ms;
    printf("Real recorded-speech fixture: %d phones; prepending 320 ms shifted initial phone by %d ms\n", a, delayed);
    assert(delayed >= 200 && delayed <= 430);
    assert(lingua_align("/completely-missing-model", argv[2], expected, audio, n, second) == LX_MODEL_MISSING);
    free(audio);
    free(shift);
}
