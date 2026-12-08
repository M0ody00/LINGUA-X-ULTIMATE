package com.linguax.app;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.webkit.*;
import android.widget.Toast;
import java.util.Locale;
import java.util.ArrayList;
import org.json.JSONObject;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import android.graphics.Bitmap;
import android.provider.MediaStore;
import android.media.AudioRecord;
import android.media.AudioFormat;
import android.media.MediaRecorder;
import android.Manifest;
import android.content.pm.PackageManager;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;
import com.google.mlkit.vision.label.ImageLabeler;
import org.json.JSONArray;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.charset.StandardCharsets;
public class MainActivity extends ComponentActivity {
private static final int LOCAL_MODEL_REQUEST = 61;
private final ExecutorService localTutorWorker = Executors.newSingleThreadExecutor();
private final AtomicBoolean localTutorBusy = new AtomicBoolean(false);
private LocalTutor localTutor;

private void localModelStatus(String error) {
    String reason = localTutor.unsupportedReason();
    if (!reason.isEmpty()) callback("localTutorStatusFeedback", "unsupported", reason);
    else callback("localTutorStatusFeedback", localTutor.hasModel() ? "ready" : "missing", error);
}
private void selectLocalModel() {
    if (!localTutor.unsupportedReason().isEmpty()) { localModelStatus(""); return; }
    if (!localTutorBusy.compareAndSet(false, true)) {
        localModelStatus("في عملية محلية شغّالة بالفعل."); return;
    }
    try {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(picker, LOCAL_MODEL_REQUEST);
    } catch (RuntimeException error) {
        localTutorBusy.set(false);
        localModelStatus("تعذر فتح مدير الملفات.");
    }
}
private void onLocalModelSelected(int result, Intent data) {
    if (result != RESULT_OK || data == null || data.getData() == null) {
        localTutorBusy.set(false);
        localModelStatus("تم إلغاء اختيار النموذج."); return;
    }
    android.net.Uri uri = data.getData();
    localTutorWorker.execute(() -> {
        String error = "";
        try { localTutor.importModel(uri); }
        catch (java.io.IOException e) { error = e.getMessage(); }
        catch (RuntimeException e) { error = "تعذر قراءة ملف النموذج."; }
        finally { localTutorBusy.set(false); }
        localModelStatus(error);
    });
}

private final ExecutorService worker=Executors.newSingleThreadExecutor(); private final ExecutorService sensorWorker=Executors.newSingleThreadExecutor(); private volatile int recordingGeneration; private String pendingPhonemePhrase; private boolean microphonePromptOpen; private final AtomicBoolean recording=new AtomicBoolean(false); private volatile boolean destroyed=false; private WebView view; private TextToSpeech tts; private boolean ready; private int phraseId; private String phraseLocale=""; private String pendingExport; private ValueCallback<android.net.Uri[]> fileCallback;
@Override public void onCreate(Bundle state){super.onCreate(state);localTutor=new LocalTutor(this);view=new WebView(this);setContentView(view);getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){if(!destroyed&&view!=null)view.evaluateJavascript("go('home')",null);}});if(android.os.Build.VERSION.SDK_INT>=35){view.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});view.requestApplyInsets();}getWindow().setStatusBarColor(0xff10172a);getWindow().setNavigationBarColor(0xff10172a);WebSettings s=view.getSettings();s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setBlockNetworkLoads(true);view.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !"file:///android_asset/index.html".equals(r.getUrl().toString());}});view.setWebChromeClient(new WebChromeClient(){@Override public boolean onCreateWindow(WebView w,boolean dialog,boolean gesture,android.os.Message msg){return false;}@Override public boolean onShowFileChooser(WebView w,ValueCallback<android.net.Uri[]> cb,FileChooserParams p){if(fileCallback!=null)fileCallback.onReceiveValue(null);fileCallback=cb;try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);String[] accepts=p.getAcceptTypes();boolean plain=false;for(String type:accepts){if("text/plain".equals(type)||".txt".equals(type))plain=true;}i.setType(plain?"text/plain":"application/json");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,43);return true;}catch(Exception e){fileCallback=null;cb.onReceiveValue(null);return true;}}});view.addJavascriptInterface(new Bridge(),"Android");tts=new TextToSpeech(this,status->ready=status==TextToSpeech.SUCCESS);view.loadUrl("file:///android_asset/index.html");}
private void callback(String fn,String... args){StringBuilder b=new StringBuilder(fn).append("(");for(int i=0;i<args.length;i++){if(i>0)b.append(",");b.append(JSONObject.quote(args[i]==null?"":args[i]));}b.append(")");runOnUiThread(()->{if(!destroyed&&view!=null)view.evaluateJavascript(b.toString(),null);});}
private String lang(String code){return TranslateLanguage.fromLanguageTag(code);}
private Translator translator(String from,String to){String a=lang(from),b=lang(to);if(a==null||b==null)throw new IllegalArgumentException("لغة غير مدعومة من محرك الترجمة");return Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(a).setTargetLanguage(b).build());}
private void translatedPack(Translator t,JSONArray input,JSONArray out,int i,String code){if(i>=input.length()){t.close();callback("packFeedback",code,out.toString(),"");return;}t.translate(input.optString(i)).addOnSuccessListener(x->{out.put(x);translatedPack(t,input,out,i+1,code);}).addOnFailureListener(e->{t.close();callback("packFeedback",code,"","تعذرت ترجمة الحزمة: "+e.getMessage());});}
private void startAudio(String phonemePhrase) {
    final boolean aligning = phonemePhrase != null;
    final String channel = aligning ? "phonemeFeedback" : "audioFeedback";
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        callback(channel, "", "إذن الميكروفون غير متاح");
        return;
    }
    if (!recording.compareAndSet(false, true)) {
        callback(channel, "", "يوجد تسجيل جارٍ");
        return;
    }
    final int generation = recordingGeneration;
    sensorWorker.execute(() -> {
        AudioRecord rec = null;
        short[] recordingPcm = null;
        try {
            int rate = AudioSignalAnalyzer.SAMPLE_RATE;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException("تعذر تهيئة الميكروفون");
            if (destroyed || generation != recordingGeneration) return;
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                throw new SecurityException("إذن الميكروفون غير متاح");
            rec = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 4096));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("تعذر تهيئة الميكروفون");
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                throw new SecurityException("تم إلغاء إذن الميكروفون");
            rec.startRecording();
            if (rec.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException("تعذر بدء التسجيل");
            short[] frame = new short[AudioSignalAnalyzer.FRAME_SAMPLES];
            AudioSignalAnalyzer analysis = new AudioSignalAnalyzer();
            int seconds = aligning ? 8 : 5;
            int maxSamples = rate * seconds;
            if (aligning) recordingPcm = new short[maxSamples];
            long deadline = android.os.SystemClock.elapsedRealtime() + seconds * 1000L + 500;
            int filled = 0, total = 0;
            while (!destroyed && generation == recordingGeneration && total < maxSamples
                    && android.os.SystemClock.elapsedRealtime() < deadline) {
                int remaining = Math.min(frame.length - filled, maxSamples - total);
                int n = rec.read(frame, filled, remaining, AudioRecord.READ_NON_BLOCKING);
                if (n < 0) throw new IllegalStateException("خطأ قراءة الصوت");
                if (n == 0) { android.os.SystemClock.sleep(10); continue; }
                if (recordingPcm != null) System.arraycopy(frame, filled, recordingPcm, total, n);
                total += n;
                filled += n;
                if (filled == frame.length) { analysis.add(frame, filled); filled = 0; }
            }
            if (destroyed || generation != recordingGeneration) return;
            if (filled > 0) analysis.add(frame, filled);
            if (aligning) {
                rec.stop();
                rec.release();
                rec = null;
                String result = PhonemeAligner.report(MainActivity.this, phonemePhrase, recordingPcm, total);
                if (!destroyed && generation == recordingGeneration) callback(channel, result, "");
                return;
            }
            if (analysis.durationSeconds() < 0.25) throw new IllegalStateException("لم تصل إشارة صوتية كافية");
            StringBuilder report = new StringBuilder(String.format(Locale.US,
                    "المدة: %.1f ثانية\nمتوسط الإشارة: %.1f dBFS\nالذروة: %.0f%%\nالهدوء التقريبي: %.0f%% · أطول فترة %.1f ثانية\nتشبع الإشارة: %.1f%%",
                    analysis.durationSeconds(), analysis.levelDbfs(), analysis.peakPercent(),
                    analysis.quietPercent(), analysis.longestQuietSeconds(), analysis.clippedPercent()));
            double contrast = analysis.quietContrastDb();
            if (Double.isFinite(contrast)) report.append(String.format(Locale.US, "\nفرق المستوى عن الفترات الهادئة: %.0f dB", contrast));
            int pitch = analysis.medianPitchHz();
            if (pitch > 0) report.append(String.format(Locale.US, "\nطبقة المقاطع ذات الإشارة الدورية: نحو %d Hz", pitch));
            if (analysis.quietPercent() > 80) report.append("\nالصوت ضعيف أو التسجيل أغلبه هادئ؛ جرّب مكانًا أهدأ وقرّب الميكروفون.");
            else if (analysis.clippedPercent() > 0.5) report.append("\nالصوت مشبع؛ جرّب إبعاد الميكروفون قليلًا.");
            report.append("\nالنتيجة تقيس جودة الإشارة ولا تقيس صحة نطق الحروف.");
            callback(channel, report.toString(), "");
        } catch (Exception e) {
            if (!destroyed && generation == recordingGeneration) callback(channel, "", "تعذر تحليل الصوت: " + e.getMessage());
        } finally {
            if (rec != null) {
                try { rec.stop(); } catch (Exception ignored) {}
                rec.release();
            }
            if (recordingPcm != null) java.util.Arrays.fill(recordingPcm, (short)0);
            recording.set(false);
        }
    });
}
@Override protected void onStop() {
    // Abandon a recording when we leave the foreground; never record during background use.
    if (recording.get()) {
        recordingGeneration++;
        callback("audioFeedback", "", "توقف التسجيل عند مغادرة التطبيق");
        callback("phonemeFeedback", "", "توقف التسجيل عند مغادرة التطبيق");
    }
    super.onStop();
}
private void openImageDocument() {
    try {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(pick, 47);
    } catch (RuntimeException ex) { callback("cameraFeedback", "", "لا يوجد تطبيق لاختيار صورة"); }
}
private void analyzeImageResult(Intent data) {
    if (data == null) { callback("cameraFeedback", "", "لم تصل صورة من الكاميرا"); return; }
    android.net.Uri uri = data.getData();
    Object extra = data.getExtras() == null ? null : data.getExtras().get("data");
    Bitmap preview = extra instanceof Bitmap ? (Bitmap) extra : null;
    if (preview == null && (uri == null || !"content".equals(uri.getScheme()))) {
        callback("cameraFeedback", "", "لم ترجع الكاميرا صورة صالحة. جرّب مرة تانية.");
        return;
    }
    sensorWorker.execute(() -> {
        Bitmap bitmap = preview;
        ImageLabeler labeler = null;
        try {
            if (bitmap == null) {
                // Decoder honors EXIF orientation; cap the decoded pixel count to bound memory.
                android.graphics.ImageDecoder.Source source = android.graphics.ImageDecoder.createSource(getContentResolver(), uri);
                bitmap = android.graphics.ImageDecoder.decodeBitmap(source, (decoder, info, s) -> {
                    android.util.Size size = info.getSize();
                    double scale = Math.min(1.0, 1024.0 / Math.max(size.getWidth(), size.getHeight()));
                    decoder.setTargetSize(Math.max(1, (int)(size.getWidth() * scale)),
                            Math.max(1, (int)(size.getHeight() * scale)));
                    decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            }
            final Bitmap readyBitmap = bitmap;
            labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS);
            final ImageLabeler active = labeler;
            active.process(InputImage.fromBitmap(readyBitmap, 0)).addOnCompleteListener(result -> {
                try {
                    if (!result.isSuccessful()) {
                        callback("cameraFeedback", "", "تعذر تصنيف الصورة محليًا.");
                        return;
                    }
                    StringBuilder labels = new StringBuilder();
                    int count = 0;
                    for (com.google.mlkit.vision.label.ImageLabel label : result.getResult()) {
                        if (label.getConfidence() < 0.5f) continue;
                        labels.append(label.getText()).append(" · ").append(Math.round(label.getConfidence() * 100)).append("%\n");
                        if (++count == 5) break;
                    }
                    callback("cameraFeedback", labels.length() == 0 ? "لم تُكتشف فئة بثقة كافية" : labels.toString(), "");
                } finally {
                    active.close();
                    readyBitmap.recycle();
                }
            });
        } catch (Exception e) {
            if (labeler != null) labeler.close();
            if (bitmap != null) bitmap.recycle();
            callback("cameraFeedback", "", "تعذر فتح الصورة أو تحليلها محليًا.");
        }
    });
}
private void requestAudio(String phonemePhrase) {
    final String channel = phonemePhrase == null ? "audioFeedback" : "phonemeFeedback";
    if (recording.get() || microphonePromptOpen) {
        callback(channel, "", "فيه تسجيل أو طلب إذن شغّال بالفعل");
        return;
    }
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
        startAudio(phonemePhrase);
        return;
    }
    pendingPhonemePhrase = phonemePhrase;
    microphonePromptOpen = true;
    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 46);
}

@Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
    super.onRequestPermissionsResult(request,permissions,results);
    if (request != 46 || !microphonePromptOpen) return;
    String pending = pendingPhonemePhrase;
    pendingPhonemePhrase = null;
    microphonePromptOpen = false;
    if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startAudio(pending);
    else callback(pending == null ? "audioFeedback" : "phonemeFeedback", "", "تم رفض إذن الميكروفون");
}
public class Bridge {
@JavascriptInterface public void localTutorStatus() { runOnUiThread(() -> localModelStatus("")); }
@JavascriptInterface public void importTutorModel() { runOnUiThread(MainActivity.this::selectLocalModel); }
@JavascriptInterface public void askTutorOffline(String language, String prompt) {
    runOnUiThread(() -> {
        if (!localTutorBusy.compareAndSet(false, true)) {
            callback("offlineTutorFeedback", "", "في عملية محلية شغّالة بالفعل."); return;
        }
        localTutorWorker.execute(() -> {
            String result = "", error = "";
            try { result = localTutor.generate(language, prompt); }
            catch (java.io.IOException e) { error = e.getMessage(); }
            finally { localTutorBusy.set(false); }
            callback("offlineTutorFeedback", result, error);
        });
    });
}

@JavascriptInterface public void translateText(String from,String to,String text){runOnUiThread(()->{try{if(text.length()>12000)throw new IllegalArgumentException("النص طويل جدًا");if(from.equals(to)){callback("translationFeedback",text,"");return;}Translator t=translator(from,to);t.downloadModelIfNeeded(new DownloadConditions.Builder().build()).addOnSuccessListener(x->t.translate(text).addOnSuccessListener(y->{t.close();callback("translationFeedback",y,"");}).addOnFailureListener(e->{t.close();callback("translationFeedback","","تعذرت الترجمة: "+e.getMessage());})).addOnFailureListener(e->{t.close();callback("translationFeedback","","تعذر تنزيل النموذج: "+e.getMessage());});}catch(Exception e){callback("translationFeedback","",e.getMessage());}});}
@JavascriptInterface public void makePack(String code,String json){runOnUiThread(()->{try{JSONArray a=new JSONArray(json);if(a.length()!=48)throw new IllegalArgumentException("عدد العبارات غير صالح");Translator t=translator("en",code);t.downloadModelIfNeeded(new DownloadConditions.Builder().build()).addOnSuccessListener(x->translatedPack(t,a,new JSONArray(),0,code)).addOnFailureListener(e->{t.close();callback("packFeedback",code,"","تعذر تنزيل النموذج: "+e.getMessage());});}catch(Exception e){callback("packFeedback",code,"",e.getMessage());}});}
@JavascriptInterface public void camera(){runOnUiThread(()->{try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),45);}catch(android.content.ActivityNotFoundException e){openImageDocument();}catch(RuntimeException e){callback("cameraFeedback","","تعذر فتح الكاميرا");}});}
@JavascriptInterface public void chooseImage(){runOnUiThread(MainActivity.this::openImageDocument); }
@JavascriptInterface public void audio(){runOnUiThread(() -> requestAudio(null));}
@JavascriptInterface public boolean phonemeAvailable(){return PhonemeAligner.available();}
@JavascriptInterface public void phonemeAudio(String expected, String locale){
    runOnUiThread(() -> {
        if (!PhonemeAligner.available()) {
            callback("phonemeFeedback", "", "نموذج محاذاة النطق غير موجود في الإصدار ده");
            return;
        }
        String words = PhonemeAligner.phrase(expected, locale);
        if (words == null) {
            callback("phonemeFeedback", "", "اختار جملة إنجليزية قصيرة بالحروف فقط، من غير أرقام");
            return;
        }
        requestAudio(words);
    });
}
@JavascriptInterface public void askAI(String endpoint,String model,String token,String system,String prompt){worker.execute(()->{HttpsURLConnection c=null;try{URL url=new URL(endpoint);if(!"https".equalsIgnoreCase(url.getProtocol())||url.getUserInfo()!=null||url.getHost().isEmpty())throw new IllegalArgumentException("عنوان HTTPS غير صالح");if(prompt.length()>30000||model.length()>200||token.length()>4000)throw new IllegalArgumentException("الطلب طويل جدًا");c=(HttpsURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(90000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);JSONObject body=new JSONObject();body.put("model",model);body.put("messages",new JSONArray().put(new JSONObject().put("role","system").put("content",system)).put(new JSONObject().put("role","user").put("content",prompt)));body.put("stream",false);try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}int status=c.getResponseCode();if(status<200||status>=300)throw new IllegalStateException("HTTP "+status);String raw;try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>1024*1024)throw new IllegalStateException("الرد كبير جدًا");out.write(buf,0,n);}raw=new String(out.toByteArray(),StandardCharsets.UTF_8);}String answer=new JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");callback("aiFeedback",answer,"");}catch(Exception e){callback("aiFeedback","","تعذر الاتصال بالمزود: "+e.getMessage());}finally{if(c!=null)c.disconnect();}});}

@JavascriptInterface public void speak(String text,String locale,float rate){runOnUiThread(()->{if(!ready||tts.setLanguage(Locale.forLanguageTag(locale))<0){Toast.makeText(MainActivity.this,"حزمة الصوت غير متاحة",Toast.LENGTH_LONG).show();return;}tts.setSpeechRate(rate);tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"phrase");});}
@JavascriptInterface public void recognize(String locale,int id){runOnUiThread(()->{phraseId=id;phraseLocale=locale;try{Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale);i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);startActivityForResult(i,41);}catch(Exception e){Toast.makeText(MainActivity.this,"خدمة التعرف الصوتي غير متاحة",Toast.LENGTH_LONG).show();}});}
@JavascriptInterface public void exportData(String json){runOnUiThread(()->{pendingExport=json;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"linguax-backup.json");try{startActivityForResult(i,42);}catch(Exception e){pendingExport=null;Toast.makeText(MainActivity.this,"تعذر فتح مدير الملفات",Toast.LENGTH_LONG).show();}});}
}
@Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==LOCAL_MODEL_REQUEST){onLocalModelSelected(result,data);return;}if(request==45||request==47){if(result==RESULT_OK)analyzeImageResult(data);else callback("cameraFeedback","","اتلغى التقاط أو اختيار الصورة");return;}if(request==43){if(fileCallback!=null){fileCallback.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new android.net.Uri[]{data.getData()}:null);fileCallback=null;}return;}if(request==41&&result==RESULT_OK&&data!=null){ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){float[] scores=data.getFloatArrayExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES);float conf=scores!=null&&scores.length>0&&Float.isFinite(scores[0])?scores[0]:-1;view.evaluateJavascript("speechFeedback("+JSONObject.quote(a.get(0))+","+phraseId+","+conf+","+JSONObject.quote(phraseLocale)+")",null);}}if(request==42){if(result==RESULT_OK&&data!=null&&pendingExport!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new Exception();out.write(pendingExport.getBytes(StandardCharsets.UTF_8));Toast.makeText(this,"تم حفظ النسخة",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"تعذر حفظ النسخة",Toast.LENGTH_LONG).show();}}pendingExport=null;}}
@Override protected void onDestroy(){destroyed=true;worker.shutdownNow();sensorWorker.shutdownNow();localTutorWorker.shutdownNow();if(tts!=null){tts.stop();tts.shutdown();}if(view!=null){view.removeJavascriptInterface("Android");view.destroy();}super.onDestroy();}
}
