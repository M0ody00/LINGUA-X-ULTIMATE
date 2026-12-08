package com.linguax.app;

import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.os.StatFs;
import com.google.mediapipe.tasks.genai.llminference.LlmInference;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.zip.ZipFile;

/** Optional on-device text generation; no downloads, requests, or prompt persistence. */
final class LocalTutor {
    private static final long MIB = 1024L * 1024;
    static final long MODEL_BYTES = 554661246L;
    static final int MAX_CHARS = 2500;
    private static final int CONTEXT_TOKENS = 1536;
    private static final int REPLY_RESERVE_TOKENS = 384;
    private final Context context;
    private final File directory;
    private final File model;

    LocalTutor(Context context) {
        this.context = context.getApplicationContext();
        this.directory = new File(this.context.getNoBackupFilesDir(), "local-tutor");
        this.model = new File(directory, "gemma3-1b-it-q4.task");
    }

    String unsupportedReason() {
        if (!Process.is64Bit() || !Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a"))
            return "التوليد المحلي يحتاج نظام Android ‏ARM64؛ التدريبات العادية تظل متاحة.";
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        if (manager == null || manager.isLowRamDevice()) return "الذاكرة غير كافية للتوليد المحلي.";
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        // This is a conservative eligibility check, not a performance guarantee.
        if (memory.totalMem < 5 * 1024 * MIB) return "هذا النموذج يحتاج جهازًا بذاكرة نحو ٦ جيجابايت أو أكثر.";
        return "";
    }

    boolean hasModel() { return model.isFile() && model.length() == MODEL_BYTES; }

    void importModel(Uri uri) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("اختر ملف النموذج من مدير الملفات.");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("تعذر تجهيز مساحة النموذج.");
        if (new StatFs(directory.getAbsolutePath()).getAvailableBytes() < MODEL_BYTES + 256 * MIB)
            throw new IOException("المساحة المتاحة غير كافية لاستيراد النموذج.");
        File staging = File.createTempFile("import-", ".tmp", directory);
        try {
            InputStream selected = context.getContentResolver().openInputStream(uri);
            if (selected == null) throw new IOException("تعذر فتح الملف المحدد.");
            try (InputStream in = selected; FileOutputStream out = new FileOutputStream(staging)) {
                transferExact(in, out, MODEL_BYTES);
                out.getFD().sync();
            }
            // Structural check only. Select trusted publisher weights; this is not signature verification.
            try (ZipFile task = new ZipFile(staging)) {
                if (task.size() < 2 || task.size() > 32) throw new IOException("بنية حزمة النموذج غير متوافقة.");
            } catch (IOException error) {
                throw new IOException("الملف ليس حزمة MediaPipe ‏Gemma 3 1B المتوقعة.");
            }
            Files.move(staging.toPath(), model.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staging.toPath());
        }
    }

    static void transferExact(InputStream in, java.io.OutputStream out, long expected) throws IOException {
        byte[] buffer = new byte[128 * 1024];
        long total = 0;
        for (int count; (count = in.read(buffer)) != -1;) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("اتلغى الاستيراد.");
            total += count;
            if (total > expected) throw new IOException("حجم الملف مختلف عن النموذج المدعوم.");
            out.write(buffer, 0, count);
        }
        if (total != expected) throw new IOException("الملف ناقص أو ليس النموذج المدعوم.");
    }

    private void ensureRuntimeAvailable() throws IOException {
        String reason = unsupportedReason();
        if (!reason.isEmpty()) throw new IOException(reason);
        if (!hasModel()) throw new IOException("استورد نموذج Gemma 3 1B أولًا. مفيش إرسال تلقائي للإنترنت.");
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        context.getSystemService(ActivityManager.class).getMemoryInfo(memory);
        if (memory.lowMemory || memory.availMem < 2500 * MIB)
            throw new IOException("الذاكرة المتاحة الآن غير كافية. اقفل التطبيقات الثقيلة وجرب تاني.");
    }

    String generate(String language, String prompt) throws IOException {
        if (prompt == null || prompt.trim().isEmpty() || prompt.length() > MAX_CHARS)
            throw new IOException("اكتب سؤالًا من ١ إلى ٢٥٠٠ حرف.");
        if (language == null || language.length() > 120) throw new IOException("اللغة المحددة غير صالحة.");
        ensureRuntimeAvailable();
        String request = "You are a concise language tutor. Explain in Arabic and use examples in " + language
                + ". Include a useful example and a small exercise if apt. Say when unsure.\nQuestion: " + prompt;
        try (LlmInference engine = LlmInference.createFromOptions(context,
                LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(model.getAbsolutePath())
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .setMaxTokens(CONTEXT_TOKENS).build())) {
            if (engine.sizeInTokens(request) > CONTEXT_TOKENS - REPLY_RESERVE_TOKENS)
                throw new IOException("السؤال طويل بالنسبة للنموذج المحلي. اختصره وجرب تاني.");
            String answer = engine.generateResponse(request);
            if (answer == null || answer.trim().isEmpty()) throw new IOException("النموذج لم يرجع ردًا. جرّب سؤالًا أقصر.");
            return answer.trim();
        } catch (RuntimeException | LinkageError error) {
            throw new IOException("تعذر تشغيل النموذج محليًا على الجهاز أو الملف غير متوافق.");
        } catch (OutOfMemoryError error) {
            throw new IOException("الذاكرة المتاحة لم تكفِ لتشغيل النموذج.");
        }
    }
}
