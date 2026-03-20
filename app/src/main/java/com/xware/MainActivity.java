package com.xware;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsetsController;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * X-WARE Android 메인 액티비티
 *
 * ── 핵심 구조 ──
 * 1. WebView가 전체 화면을 차지
 * 2. assets/www/index.html 을 로드
 * 3. AndroidBridge (JavascriptInterface) 를 통해
 *    JS ↔ Java 통신
 * 4. YouTube 검색 / 가사 / 자동완성은 Java에서 HTTP 요청 후
 *    결과를 JS 콜백으로 전달
 * 5. YouTube 재생은 YouTube IFrame API (JS 내부) 가 직접 처리
 */
public class MainActivity extends AppCompatActivity {

    private WebView mWebView;
    private AndroidBridge mBridge;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ── 상태바 투명, 다크 아이콘 ──────────────────────────
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            View decor = getWindow().getDecorView();
            WindowInsetsController ctrl = decor.getWindowInsetsController();
            if (ctrl != null) {
                ctrl.setSystemBarsAppearance(
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } else {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
        }
        getWindow().setNavigationBarColor(Color.parseColor("#0A0A12"));

        // ── WebView 설정 ───────────────────────────────────────
        mWebView = new WebView(this);
        setContentView(mWebView);

        WebSettings ws = mWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);             // localStorage 허용
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false); // 자동 재생 허용
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(true);
        ws.setLoadsImagesAutomatically(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setUserAgentString(
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Mobile Safari/537.36");

        // ── JavascriptInterface 등록 ───────────────────────────
        mBridge = new AndroidBridge(this, mWebView);
        mWebView.addJavascriptInterface(mBridge, "Android");

        // ── WebViewClient: 외부 링크 인터셉트 ─────────────────
        mWebView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                    android.webkit.WebView view, android.webkit.WebResourceRequest request) {
                String url = request.getUrl().toString();
                // youtube.com/watch 링크 — 앱 내부에서 처리 (IFrame API 사용)
                if (url.startsWith("https://www.youtube.com/") ||
                    url.startsWith("https://i.ytimg.com/") ||
                    url.startsWith("https://lrclib.net/") ||
                    url.startsWith("https://suggestqueries.google.com/")) {
                    return false; // WebView 내에서 처리
                }
                return false;
            }
        });

        // ── WebChromeClient: 콘솔 로그 ────────────────────────
        mWebView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage msg) {
                android.util.Log.d("XWare",
                    msg.messageLevel() + " " + msg.message() +
                    " [" + msg.sourceId() + ":" + msg.lineNumber() + "]");
                return true;
            }
        });

        // ── HTML 로드 ──────────────────────────────────────────
        mWebView.loadUrl("file:///android_asset/www/index.html");
    }

    @Override
    public void onBackPressed() {
        // NP 오버레이 닫기 or 뒤로가기
        mWebView.evaluateJavascript(
            "(function(){ " +
            "  if(document.getElementById('np')?.classList.contains('on')) { closeNP(); return true; }" +
            "  return false;" +
            "})()",
            value -> {
                if (!"true".equals(value)) {
                    super.onBackPressed();
                }
            });
    }

    @Override
    protected void onDestroy() {
        if (mBridge != null) mBridge.shutdown();
        if (mWebView != null) {
            mWebView.stopLoading();
            mWebView.destroy();
        }
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 백그라운드에서도 오디오 재생 유지 (WebView 일시정지 안 함)
    }

    @Override
    protected void onResume() {
        super.onResume();
        mWebView.onResume();
    }
}
