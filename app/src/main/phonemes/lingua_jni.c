#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include "lingua_alignment.h"

JNIEXPORT jstring JNICALL Java_com_linguax_app_PhonemeAligner_alignNative(
    JNIEnv *env, jclass cls, jstring hmm, jstring dict, jstring phrase, jshortArray audio, jint samples) {
    (void)cls;
    if (!hmm || !dict || !phrase || !audio || samples < 4800 || samples > LINGUA_MAX_PCM_SAMPLES ||
        (*env)->GetArrayLength(env, audio) < samples) return (*env)->NewStringUTF(env, "!ERROR:-1");
    const char *h = NULL, *d = NULL, *p = NULL;
    jshort *buffer = malloc((size_t)samples * sizeof(*buffer));
    if (!buffer) return (*env)->NewStringUTF(env, "!ERROR:-1");
    char response[LINGUA_MAX_PHONES * 96];
    lingua_phone results[LINGUA_MAX_PHONES];
    h = (*env)->GetStringUTFChars(env, hmm, NULL);
    if (!h) goto java_error;
    d = (*env)->GetStringUTFChars(env, dict, NULL);
    if (!d) goto java_error;
    p = (*env)->GetStringUTFChars(env, phrase, NULL);
    if (!p) goto java_error;
    (*env)->GetShortArrayRegion(env, audio, 0, samples, buffer);
    if ((*env)->ExceptionCheck(env)) goto java_error;
    int n = lingua_align(h, d, p, (const int16_t *)buffer, (size_t)samples, results);
    if (n <= 0) snprintf(response, sizeof(response), "!ERROR:%d", n);
    else {
        size_t written = 0;
        for (int i = 0; i < n; i++) {
            const lingua_phone *f = results + i;
            size_t left = sizeof(response) - written;
            int len = snprintf(response + written, left, "%s\t%s\t%d\t%d\n",
                               f->word, f->phone, f->start_ms, f->duration_ms);
            if (len < 0 || (size_t)len >= left) {
                snprintf(response, sizeof(response), "!ERROR:%d", LX_NO_ALIGNMENT);
                break;
            }
            written += (size_t)len;
        }
    }
    (*env)->ReleaseStringUTFChars(env, phrase, p);
    (*env)->ReleaseStringUTFChars(env, dict, d);
    (*env)->ReleaseStringUTFChars(env, hmm, h);
    free(buffer);
    return (*env)->NewStringUTF(env, response);
java_error:
    if (p) (*env)->ReleaseStringUTFChars(env, phrase, p);
    if (d) (*env)->ReleaseStringUTFChars(env, dict, d);
    if (h) (*env)->ReleaseStringUTFChars(env, hmm, h);
    free(buffer);
    return NULL;
}
