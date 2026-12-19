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
    private final ExecutorService aiWorker=Executors.newSingleThreadExecutor();
    private final java.util.concurrent.atomic.AtomicBoolean aiRunning=new java.util.concurrent.atomic.AtomicBoolean(false);
    @Override public void onCreate(Bundle b){super.onCreate(b);web=new WebView(this);setContentView(web);getWindow().setStatusBarColor(0xff14161b);getWindow().setNavigationBarColor(0xff14161b);
        WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient(){@Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){WebResourceResponse res=loader.shouldInterceptRequest(r.getUrl());return res!=null?res:new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !r.getUrl().toString().startsWith(ORIGIN);}});
        web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,11);return true;}catch(Exception e){chooser.onReceiveValue(null);chooser=null;return false;}}});
        web.addJavascriptInterface(new Bridge(),"StickerNative");web.loadUrl(ORIGIN+"index.html");
    }
    private void js(String f,String...args){StringBuilder a=new StringBuilder("window.").append(f).append("(");for(int i=0;i<args.length;i++){if(i>0)a.append(',');a.append(JSONObject.quote(args[i]));}a.append(")");runOnUiThread(()->{if(!isFinishing()&&web!=null)web.evaluateJavascript(a.toString(),null);});}
    private void msg(String text){js("nativeMessage",text);}
    private static byte[] decode(String url){return Base64.decode(url.substring(url.indexOf(',')+1),Base64.DEFAULT);}
    public class Bridge {
        @JavascriptInterface public void generateCaptions(String data,String tone,String token){
            if(!aiRunning.compareAndSet(false,true)){js("nativeAiError",token,"Eine KI-Anfrage läuft bereits.");return;}
            try{aiWorker.execute(()->{
                try{NanoCaptions.generate(data,tone,(text)->js("nativeAiStatus",token,text),(text)->js("nativeAiDone",token,text));}
                catch(InterruptedException e){Thread.currentThread().interrupt();js("nativeAiError",token,"Anfrage abgebrochen.");}
                catch(Exception e){android.util.Log.w("StickerwerkAI","Caption generation failed",e);js("nativeAiError",token,"KI derzeit nicht verfügbar: "+(e instanceof IOException?e.getMessage():"AICore prüfen oder später erneut versuchen."));}
                finally{aiRunning.set(false);}
            });}catch(RejectedExecutionException e){aiRunning.set(false);js("nativeAiError",token,"KI nicht verfügbar.");}
        }
        @JavascriptInterface public void segment(String data,String token){worker.execute(()->{try{byte[] bytes=decode(data);Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bitmap==null)throw new IOException("Bild ungültig");if(segmenter==null)segmenter=SubjectSegmentation.getClient(new SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build());segmenter.process(InputImage.fromBitmap(bitmap,0)).addOnSuccessListener(worker,result->{try{FloatBuffer f=result.getForegroundConfidenceMask();if(f==null)throw new IOException("Keine Maske");int w=bitmap.getWidth(),h=bitmap.getHeight();f.rewind();int[] pix=new int[w*h];for(int i=0;i<pix.length;i++){int a=Math.round(255*Math.max(0,Math.min(1,f.get())));pix[i]=(a<<24)|0x00ffffff;}Bitmap mask=Bitmap.createBitmap(pix,w,h,Bitmap.Config.ARGB_8888);ByteArrayOutputStream out=new ByteArrayOutputStream();mask.compress(Bitmap.CompressFormat.PNG,100,out);js("nativeSegmentDone",token,"data:image/png;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP));mask.recycle();}catch(Exception e){js("nativeSegmentError",token,e.toString());}finally{bitmap.recycle();}}).addOnFailureListener(worker,e->{bitmap.recycle();js("nativeSegmentError",token,"Modell noch nicht verfügbar oder Erkennung fehlgeschlagen. Prüfe Play-Dienste und versuche es erneut.");});}catch(Exception e){js("nativeSegmentError",token,e.toString());}});}
        @JavascriptInterface public void exportPack(String json){worker.execute(()->{try{JSONObject p=PackProvider.savePack(MainActivity.this,new JSONObject(json));runOnUiThread(()->{try{Intent i=new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");i.putExtra("sticker_pack_id",p.optString("id"));i.putExtra("sticker_pack_authority",getPackageName()+".stickers");i.putExtra("sticker_pack_name",p.optString("name"));startActivityForResult(i,13);}catch(ActivityNotFoundException e){msg("WhatsApp ist nicht installiert oder unterstützt den Paketimport nicht.");}});}catch(Exception e){msg("Paket konnte nicht erstellt werden: "+e.getMessage());}});}
        @JavascriptInterface public void download(String data,String name){runOnUiThread(()->{if(pendingFile!=null){msg("Ein Export läuft bereits.");return;}try{pendingFile=decode(data);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/webp").putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,12);}catch(Exception e){pendingFile=null;msg("Export nicht möglich.");}});}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==11&&chooser!=null){chooser.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);chooser=null;}else if(request==12){byte[] b=pendingFile;pendingFile=null;if(result==RESULT_OK&&data!=null&&b!=null){try(OutputStream o=getContentResolver().openOutputStream(data.getData())){if(o==null)throw new IOException();o.write(b);msg("Sticker exportiert.");}catch(Exception e){msg("Speichern fehlgeschlagen.");}}}else if(request==13){if(result==RESULT_OK)msg("WhatsApp hat den Paketimport bestätigt.");else if(data!=null&&data.getStringExtra("validation_error")!=null)msg(data.getStringExtra("validation_error"));else msg("WhatsApp-Import nicht bestätigt.");}}
    @Override protected void onDestroy(){if(segmenter!=null)segmenter.close();worker.shutdown();aiWorker.shutdownNow();if(chooser!=null)chooser.onReceiveValue(null);if(web!=null){web.removeJavascriptInterface("StickerNative");web.destroy();web=null;}super.onDestroy();}
}
