package com.linguax.app;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** Optional US-English acoustic alignment, backed by PocketSphinx, without network I/O. */
final class PhonemeAligner {
    private static final String ASSET = "phoneme/en-us-5.0.4";
    private static final String[] MODEL_FILES = {
        "acoustic/feat.params", "acoustic/mdef", "acoustic/means", "acoustic/noisedict",
        "acoustic/sendump", "acoustic/transition_matrices", "acoustic/variances", "dictionary.dict"
    };
    private static final boolean AVAILABLE = loadNativeLibrary();
    private static boolean loadNativeLibrary() {
        try { System.loadLibrary("linguax_phonemes"); return true; }
        catch (LinkageError | SecurityException unavailable) { return false; }
    }
    static boolean available() { return AVAILABLE; }

    static String phrase(String text, String locale) {
        if (text == null || text.length() > 240 || locale == null ||
            !"en".equalsIgnoreCase(Locale.forLanguageTag(locale).getLanguage())) return null;
        String words = text.toLowerCase(Locale.ROOT).replace('\u2019', '\'')
                .replaceAll("[\\p{Punct}&&[^']]+", " ").replaceAll("\\s+", " ").trim();
        if (words.length() > 120 || !words.matches("[a-z]+(?:'[a-z]+)*(?: [a-z]+(?:'[a-z]+)*){0,11}"))
            return null;
        for (String word : words.split(" ")) if (word.length() >= 48) return null;
        return words;
    }

    static String report(Context context, String phrase, short[] pcm, int samples) throws IOException {
        if (!AVAILABLE) throw new IOException("نموذج محاذاة النطق مش موجود في البناء ده");
        File root = new File(context.getNoBackupFilesDir(), ASSET);
        boolean needsInstall = false;
        for (String name : MODEL_FILES) {
            if (new File(root, name).length() == 0) { needsInstall = true; break; }
        }
        if (needsInstall) for (String name : MODEL_FILES) {
            File target = new File(root, name);
            if (target.length() > 0) continue;
            File parent = target.getParentFile();
            if (parent == null || (!parent.isDirectory() && !parent.mkdirs()))
                throw new IOException("تعذر تجهيز نموذج النطق المحلي");
            File tmp = new File(parent, target.getName() + ".part");
            try (InputStream in = context.getAssets().open(ASSET + "/" + name)) {
                Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            if (tmp.length() == 0) throw new IOException("ملف نموذج نطق ناقص");
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        String result = alignNative(new File(root, "acoustic").getAbsolutePath(),
                new File(root, "dictionary.dict").getAbsolutePath(), phrase, pcm, samples);
        if (result == null || result.startsWith("!ERROR")) {
            String reason = switch (result == null ? "" : result) {
                case "!ERROR:-2" -> "التسجيل مش واضح كفاية. قرّب الميكروفون وجرّب تاني.";
                case "!ERROR:-3" -> "تعذر تحميل النموذج الإنجليزي المحلي.";
                case "!ERROR:-4" -> "في كلمة مش موجودة في القاموس الصوتي. اختار جملة أبسط.";
                case "!ERROR:-1" -> "تعذر تحليل صيغة الجملة أو التسجيل.";
                default -> "المحرك ماقدرش يحاذي التسجيل بالجملة.";
            };
            throw new IOException(reason);
        }
        StringBuilder out = new StringBuilder("أصوات الإنجليزية الأمريكية (ARPAbet)\n");
        String prev = "";
        for (String row : result.split("\n")) {
            String[] col = row.split("\t");
            if (col.length != 4 || !col[0].matches("[a-z'()0-9]+") || !col[1].matches("[A-Z0-9]+")
                    || !col[2].matches("\\d{1,5}") || !col[3].matches("[1-9]\\d{0,4}"))
                throw new IOException("تعذر قراءة نتائج محاذاة التسجيل");
            if (!col[0].equals(prev)) {
                out.append('\n').append(col[0]).append(":\n");
                prev = col[0];
            }
            out.append(col[1]).append(" · ").append(col[2]).append(" ms · المدة ").append(col[3]).append(" ms\n");
        }
        out.append("\nدي محاذاة تقريبية للجملة المكتوبة مع التسجيل، مش درجة صحة للنطق ولا تأكيد إنك قلت نفس الكلمات.");
        return out.toString();
    }

    private static native String alignNative(String acousticModel, String dictionary, String expected,
                                             short[] pcm, int samples);
}
