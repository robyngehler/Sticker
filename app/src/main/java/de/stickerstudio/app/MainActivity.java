package de.stickerstudio.app;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.*;
import androidx.webkit.WebViewAssetLoader;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;
import org.json.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final String ORIGIN="https://appassets.androidplatform.net/assets/";
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private SubjectSegmenter segmenter;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private byte[] pendingFile;
    private String pendingMime="image/webp";
    private final Object libraryLock=new Object();
    private final java.util.concurrent.atomic.AtomicBoolean packRunning=new java.util.concurrent.atomic.AtomicBoolean(false);
    private String packToken;
    private final ScheduledExecutorService aiWorker=Executors.newSingleThreadScheduledExecutor();
    private final NanoCaptions nano=new NanoCaptions();
    private volatile boolean foreground=false,modelUiReady=false;
    private final java.util.concurrent.atomic.AtomicBoolean refreshQueued=new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicBoolean aiRunning=new java.util.concurrent.atomic.AtomicBoolean(false);
    @Override public void onCreate(Bundle b){super.onCreate(b);web=new WebView(this);setContentView(web);getWindow().setStatusBarColor(0xff14161b);getWindow().setNavigationBarColor(0xff14161b);
        WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient(){@Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){WebResourceResponse res=loader.shouldInterceptRequest(r.getUrl());return res!=null?res:new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !r.getUrl().toString().startsWith(ORIGIN);}});
        web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;boolean json=false;for(String type:p.getAcceptTypes())if(type!=null&&(type.contains("json")||type.equals(".json")))json=true;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(json?"application/json":"image/*").addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,11);return true;}catch(Exception e){chooser.onReceiveValue(null);chooser=null;return false;}}});
        web.addJavascriptInterface(new Bridge(),"StickerNative");web.loadUrl(ORIGIN+"index.html");
        aiWorker.scheduleWithFixedDelay(()->{if(foreground&&modelUiReady&&!aiRunning.get())refreshModel(false);},5,10,TimeUnit.SECONDS);
    }
    private void js(String f,String...args){StringBuilder a=new StringBuilder("window.").append(f).append("(");for(int i=0;i<args.length;i++){if(i>0)a.append(',');a.append(JSONObject.quote(args[i]));}a.append(")");runOnUiThread(()->{if(!isFinishing()&&web!=null)web.evaluateJavascript(a.toString(),null);});}
    private void msg(String text){js("nativeMessage",text);}
    private static byte[] decode(String url){return Base64.decode(url.substring(url.indexOf(',')+1),Base64.DEFAULT);}
    private static String diagnostic(String stage, Throwable error){
        android.util.Log.w("Klebenskrise",stage,error);
        StringBuilder text=new StringBuilder(stage);
        for(Throwable e=error;e!=null;){
            text.append(" · ").append(e.getClass().getSimpleName());
            if(e instanceof com.google.mlkit.common.MlKitException)text.append(" (ML Kit Code ").append(((com.google.mlkit.common.MlKitException)e).getErrorCode()).append(")");
            if(e instanceof com.google.android.gms.common.api.ApiException)text.append(" (Play-Dienste Code ").append(((com.google.android.gms.common.api.ApiException)e).getStatusCode()).append(")");
            if(e.getMessage()!=null&&!e.getMessage().isEmpty())text.append(": ").append(e.getMessage());
            Throwable next=e.getCause();if(next==e)break;e=next;
        }
        return text.toString();
    }
    private void packResult(String token,String state,String message){
        if(!"awaiting".equals(state))packRunning.set(false);
        js("nativePackResult",token,state,message);
    }
    private void modelStatus(String state,String message){js("nativeModelStatus",state,message);}
    private void refreshModel(boolean retry){
        try{nano.prepare(retry,this::modelStatus);}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(Exception e){modelStatus("error",diagnostic("AICore Modellstatus / Download",e));}
    }
    private void requestRefresh(boolean retry){
        if(!refreshQueued.compareAndSet(false,true))return;
        try{aiWorker.execute(()->{try{if(foreground&&!aiRunning.get())refreshModel(retry);}finally{refreshQueued.set(false);}});}
        catch(RejectedExecutionException e){refreshQueued.set(false);}
    }
    @Override protected void onResume(){super.onResume();foreground=true;if(modelUiReady)requestRefresh(false);}
    @Override protected void onPause(){foreground=false;super.onPause();}
    private android.util.AtomicFile libraryFile(){return new android.util.AtomicFile(new File(getFilesDir(),"sticker-library.json"));}
    public class Bridge {
        @JavascriptInterface public String readLibrary(){
            synchronized(libraryLock){try{
                android.util.AtomicFile f=libraryFile();
                if(!f.getBaseFile().exists()&&!new File(f.getBaseFile().getPath()+".bak").exists())return "{\"state\":\"missing\"}";
                return new JSONObject().put("state","ok").put("data",new String(f.readFully(),java.nio.charset.StandardCharsets.UTF_8)).toString();
            }catch(Exception e){android.util.Log.e("Klebenskrise","Library read",e);return "{\"state\":\"error\"}";}}
        }
        @JavascriptInterface public boolean writeLibrary(String data){
            synchronized(libraryLock){android.util.AtomicFile f=libraryFile();FileOutputStream stream=null;try{
                byte[] bytes=data.getBytes(java.nio.charset.StandardCharsets.UTF_8);if(bytes.length>64*1024*1024)throw new IOException("Library too large");
                new JSONArray(data);
                stream=f.startWrite();stream.write(bytes);f.finishWrite(stream);return true;
            }catch(Exception e){if(stream!=null)f.failWrite(stream);android.util.Log.e("Klebenskrise","Library write",e);return false;}}
        }
        @JavascriptInterface public void backupLibrary(String data){
            runOnUiThread(()->{if(pendingFile!=null){msg("Ein Export läuft bereits.");return;}
                try{pendingFile=data.getBytes(java.nio.charset.StandardCharsets.UTF_8);pendingMime="application/json";
                    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(pendingMime).putExtra(Intent.EXTRA_TITLE,"Klebenskrise-Sicherung.json");startActivityForResult(i,12);
                }catch(Exception e){pendingFile=null;msg("Sicherung konnte nicht geöffnet werden.");}
            });
        }

        @JavascriptInterface public void modelReady(){modelUiReady=true;requestRefresh(false);}
        @JavascriptInterface public void refreshNano(){requestRefresh(true);}

        @JavascriptInterface public void generateCaptions(String data,String tone,String token){
            if(!aiRunning.compareAndSet(false,true)){js("nativeAiError",token,"Eine KI-Anfrage läuft bereits.");return;}
            try{aiWorker.execute(()->{
                try{if(!foreground||!nano.generate(data,tone,(text)->js("nativeAiStatus",token,text),(text)->js("nativeAiDone",token,text),MainActivity.this::modelStatus))js("nativeAiDeferred",token,"Modell noch nicht einsatzbereit. Status wird automatisch geprüft.");}
                catch(InterruptedException e){Thread.currentThread().interrupt();js("nativeAiError",token,"Anfrage abgebrochen.");}
                catch(Exception e){js("nativeAiError",token,diagnostic("Gemini Nano",e));}
                finally{aiRunning.set(false);}
            });}catch(RejectedExecutionException e){aiRunning.set(false);js("nativeAiError",token,"KI nicht verfügbar.");}
        }
        @JavascriptInterface public void segment(String data,String token){worker.execute(()->{try{byte[] bytes=decode(data);Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bitmap==null)throw new IOException("Bild ungültig");if(segmenter==null)segmenter=SubjectSegmentation.getClient(new SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build());segmenter.process(InputImage.fromBitmap(bitmap,0)).addOnSuccessListener(worker,result->{try{FloatBuffer f=result.getForegroundConfidenceMask();if(f==null)throw new IOException("Keine Vordergrundmaske erhalten");int w=bitmap.getWidth(),h=bitmap.getHeight();f.rewind();if(f.remaining()!=w*h)throw new IOException("Maskengröße: "+f.remaining()+" statt "+(w*h)+" Werte");int[] pix=new int[w*h];for(int i=0;i<pix.length;i++){int a=Math.round(255*Math.max(0,Math.min(1,f.get())));pix[i]=(a<<24)|0x00ffffff;}Bitmap mask=Bitmap.createBitmap(pix,w,h,Bitmap.Config.ARGB_8888);ByteArrayOutputStream out=new ByteArrayOutputStream();mask.compress(Bitmap.CompressFormat.PNG,100,out);js("nativeSegmentDone",token,"data:image/png;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP));mask.recycle();}catch(Exception e){js("nativeSegmentError",token,diagnostic("Maskenverarbeitung",e));}finally{bitmap.recycle();}}).addOnFailureListener(worker,e->{bitmap.recycle();js("nativeSegmentError",token,diagnostic("ML Kit Motiverkennung",e));});}catch(Exception e){js("nativeSegmentError",token,diagnostic("Bildvorbereitung / Modellinitialisierung",e));}});}
        @JavascriptInterface public void exportPack(String json,String token){
            if(!packRunning.compareAndSet(false,true)){js("nativePackResult",token,"error","Ein WhatsApp-Import läuft bereits.");return;}
            try{worker.execute(()->{
                try{
                    JSONObject p=PackProvider.savePack(MainActivity.this,new JSONObject(json));
                    runOnUiThread(()->{
                        try{
                            Intent i=new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
                            i.putExtra("sticker_pack_id",p.optString("id"));
                            i.putExtra("sticker_pack_authority",getPackageName()+".stickers");
                            i.putExtra("sticker_pack_name",p.optString("name"));
                            packToken=token;
                            startActivityForResult(i,13);
                            packResult(token,"awaiting","Bitte den Import in WhatsApp bestätigen.");
                        }catch(Exception e){packToken=null;packResult(token,"error",diagnostic("WhatsApp öffnen",e));}
                    });
                }catch(Exception e){packResult(token,"error",diagnostic("Sticker-Paket vorbereiten",e));}
            });}catch(RejectedExecutionException e){packResult(token,"error",diagnostic("Import starten",e));}
        }
        @JavascriptInterface public void download(String data,String name){runOnUiThread(()->{if(pendingFile!=null){msg("Ein Export läuft bereits.");return;}try{pendingFile=decode(data);pendingMime="image/webp";Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/webp").putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,12);}catch(Exception e){pendingFile=null;msg("Export nicht möglich.");}});}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==11&&chooser!=null){chooser.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);chooser=null;}else if(request==12){byte[] b=pendingFile;pendingFile=null;if(result==RESULT_OK&&data!=null&&b!=null){try(OutputStream o=getContentResolver().openOutputStream(data.getData())){if(o==null)throw new IOException();o.write(b);msg("application/json".equals(pendingMime)?"Beweismaterial gesichert.":"Sticker entkommen. Export erfolgreich.");}catch(Exception e){msg("Speichern fehlgeschlagen.");}}}else if(request==13){String token=packToken;packToken=null;if(token==null){packRunning.set(false);return;}String error=data==null?null:data.getStringExtra("validation_error");if(error!=null&&!error.isEmpty())packResult(token,"error","WhatsApp: "+error);else if(result==RESULT_OK)packResult(token,"confirmed","WhatsApp-Import bestätigt. Ab in den Gruppenchat.");else packResult(token,"cancelled","WhatsApp-Import nicht bestätigt (Ergebnis "+result+").");}}
    @Override protected void onDestroy(){if(segmenter!=null)segmenter.close();worker.shutdown();foreground=false;try{aiWorker.execute(nano::close);}catch(RejectedExecutionException ignored){}aiWorker.shutdown();if(chooser!=null)chooser.onReceiveValue(null);if(web!=null){web.removeJavascriptInterface("StickerNative");web.destroy();web=null;}super.onDestroy();}
}
