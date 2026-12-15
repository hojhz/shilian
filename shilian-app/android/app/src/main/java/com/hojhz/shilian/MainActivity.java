package com.hojhz.shilian;

import android.webkit.WebView;

import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeActivity;
import com.hojhz.shilian.plugins.HealthConnectPlugin;
import com.hojhz.shilian.plugins.UpdatePlugin;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(android.os.Bundle savedInstanceState) {
        registerPlugin(HealthConnectPlugin.class);
        registerPlugin(UpdatePlugin.class);
        super.onCreate(savedInstanceState);
        suppressLongPressMenu();
    }

    /**
     * 关掉 WebView 默认的长按菜单：长按链接会弹出 "https://localhost/xxx.html" 预览、
     * 长按文字会弹选择浮层，这里统一吞掉；但输入框（EDIT_TEXT）内的长按仍放行，
     * 以便选中文字 / 粘贴。
     */
    private void suppressLongPressMenu() {
        Bridge bridge = getBridge();
        if (bridge == null) return;
        WebView webView = bridge.getWebView();
        if (webView == null) return;
        webView.setOnLongClickListener(v -> {
            WebView.HitTestResult result = webView.getHitTestResult();
            if (result != null && result.getType() == WebView.HitTestResult.EDIT_TEXT_TYPE) {
                return false; // 输入框内保留长按选词/粘贴
            }
            return true; // 其余一律吞掉：不再出现 .html 链接菜单与文字选择浮层
        });
        // 双保险：任何情况下都不弹原生长按上下文菜单（链接预览等）
        webView.setOnCreateContextMenuListener((view, menu, info) -> {});
    }
}
