#include "lingua_alignment.h"
#include <pocketsphinx.h>
#include <pocketsphinx/alignment.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int valid_phrase(const char *s) {
    size_t n, word_len = 0, words = 1;
    if (!s || !(n = strlen(s)) || n > 120) return 0;
    for (size_t i = 0; i < n; i++) {
        char c = s[i];
        if (c >= 'a' && c <= 'z') {
            if (++word_len >= 48) return 0;
        } else if (c == '\'' && word_len && i + 1 < n && s[i + 1] >= 'a' && s[i + 1] <= 'z') {
            if (++word_len >= 48) return 0;
        } else if (c == ' ' && word_len && i + 1 < n) {
            word_len = 0;
            if (++words > 12) return 0;
        } else return 0;
    }
    return 1;
}

static int has_signal(const int16_t *pcm, size_t n) {
    /* An amplitude guardrail, not a speaker-identity or pronunciation detector. */
    size_t active_blocks = 0;
    for (size_t start = 0; start + 320 <= n; start += 320) {
        uint64_t energy = 0;
        for (size_t y = start; y < start + 320; y++) {
            int32_t v = pcm[y];
            energy += (uint32_t)(v * v);
        }
        if (energy >= UINT64_C(320) * 260 * 260 && ++active_blocks >= 9) return 1;
    }
    return 0;
}

static int decode(ps_decoder_t *ps, const int16_t *pcm, size_t n) {
    if (ps_start_utt(ps) < 0) return -1;
    int read = ps_process_raw(ps, pcm, n, 0, 1);
    int end = ps_end_utt(ps);
    return read < 0 || end < 0 ? -1 : 0;
}

int lingua_align(const char *hmm, const char *dictionary, const char *text,
                 const int16_t *pcm, size_t samples, lingua_phone out[LINGUA_MAX_PHONES]) {
    if (!hmm || !dictionary || !pcm || !out || samples < 4800 ||
        samples > LINGUA_MAX_PCM_SAMPLES || !valid_phrase(text)) return LX_BAD_INPUT;
    if (!has_signal(pcm, samples)) return LX_NO_SPEECH;
    ps_config_t *cfg = ps_config_init(NULL);
    if (!cfg) return LX_MODEL_MISSING;
    ps_config_set_str(cfg, "hmm", hmm);
    ps_config_set_str(cfg, "dict", dictionary);
    ps_config_set_str(cfg, "lm", NULL); /* transcript constrained, no free speech model */
    ps_config_set_str(cfg, "loglevel", "ERROR");
    ps_config_set_int(cfg, "frate", 100); /* 10 ms ticks */
    ps_config_set_float(cfg, "samprate", 16000);
    ps_decoder_t *ps = ps_init(cfg);
    ps_config_free(cfg);
    if (!ps) return LX_MODEL_MISSING;
    int rc = LX_NO_ALIGNMENT;
    char sentence[121];
    memcpy(sentence, text, strlen(text) + 1);
    for (char *p = sentence; p;) {
        char *next = strchr(p, ' ');
        if (next) *next++ = '\0';
        char *pronunciation = ps_lookup_word(ps, p);
        if (!pronunciation) { rc = LX_UNKNOWN_WORD; goto done; }
        free(pronunciation);
        p = next;
    }

    if (ps_set_align_text(ps, text) < 0 || decode(ps, pcm, samples) < 0 ||
        ps_set_alignment(ps, NULL) < 0 || decode(ps, pcm, samples) < 0) goto done;
    ps_alignment_t *al = ps_get_alignment(ps);
    if (!al) goto done;
    int count = 0;
    int previous_end = 0;
    for (ps_alignment_iter_t *w = ps_alignment_words(al); w; w = ps_alignment_iter_next(w)) {
        const char *word = ps_alignment_iter_name(w);
        if (!word || word[0] == '<' || word[0] == '[' || word[0] == '+') continue;
        for (ps_alignment_iter_t *p = ps_alignment_iter_children(w); p; p = ps_alignment_iter_next(p)) {
            const char *phone = ps_alignment_iter_name(p);
            int start = 0, duration = 0;
            ps_alignment_iter_seg(p, &start, &duration);
            if (!phone || start < previous_end || duration <= 0 ||
                start + duration > (int)(samples / 160) + 2 || count == LINGUA_MAX_PHONES) {
                ps_alignment_iter_free(p);
                ps_alignment_iter_free(w);
                goto done;
            }
            snprintf(out[count].word, sizeof(out[count].word), "%s", word);
            snprintf(out[count].phone, sizeof(out[count].phone), "%s", phone);
            out[count].start_ms = 10 * start;
            out[count].duration_ms = 10 * duration;
            previous_end = start + duration;
            count++;
        }
    }
    if (count) rc = count;
done:
    ps_free(ps);
    return rc;
}
