package com.fongmi.android.tv.server.process;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.server.impl.Process;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.dialog.AboutDialog;
import com.fongmi.android.tv.utils.GithubProxy;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;

/**
 * GitHub 加速源远程填写页：手机扫描 TV 端「关于 → GitHub 加速源」弹窗里的二维码后打开，
 * 在网页上输入加速源 URL 提交，直接写进当前设备的加速源配置并实时刷新 TV 弹窗。
 * 模式对齐 {@link RemoteTrustSetup}（GET 出表单、POST 保存后回带结果的同页）。
 */
public class GithubProxySetup implements Process {

    public static final String PATH = "/github/proxy/setup";

    @Override
    public boolean isRequest(IHTTPSession session, String url) {
        return url.equals(PATH);
    }

    @Override
    public Response doResponse(IHTTPSession session, String url, Map<String, String> files) {
        if (session.getMethod() == NanoHTTPD.Method.POST) return save(session.getParms());
        return page("");
    }

    private Response save(Map<String, String> params) {
        String value = params == null ? "" : params.get("url");
        String source = TextUtils.isEmpty(value) ? "" : value.trim();
        if (TextUtils.isEmpty(source)) return page(ResUtil.getString(R.string.setting_github_proxy_invalid), Response.Status.BAD_REQUEST);
        if (!source.startsWith("http://") && !source.startsWith("https://")) {
            return page(ResUtil.getString(R.string.setting_github_proxy_invalid), Response.Status.BAD_REQUEST);
        }
        Setting.putGithubProxy(GithubProxy.addSource(source));
        App.post(() -> Notify.show(ResUtil.getString(R.string.setting_github_proxy_remote_added, source)));
        AboutDialog.onGithubProxyRemoteSaved();
        return page(ResUtil.getString(R.string.setting_github_proxy_remote_saved, source));
    }

    private Response page(String message) {
        return page(message, Response.Status.OK);
    }

    private Response page(String message, Response.Status status) {
        Response response = NanoHTTPD.newFixedLengthResponse(status, "text/html; charset=utf-8", html(message));
        response.addHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
        response.addHeader("Pragma", "no-cache");
        return response;
    }

    private String html(String message) {
        List<String> sources = GithubProxy.getSources();
        String active = GithubProxy.getActive();
        StringBuilder list = new StringBuilder();
        for (String source : sources) {
            boolean isActive = source.equals(active);
            list.append("<li").append(isActive ? " class=\"active\"" : "").append(">").append(escape(source));
            if (isActive) list.append(" <span class=\"tag\">").append(escape(currentLabel())).append("</span>");
            list.append("</li>");
        }
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">"
                + "<title>" + escape(pageTitle()) + "</title><style>"
                + "html,body{margin:0;background:#f4f6f8;color:#202124;font:15px/1.5 -apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif}"
                + "main{box-sizing:border-box;max-width:520px;margin:0 auto;padding:22px 16px}"
                + "h1{margin:0 0 8px;font-size:22px;font-weight:700}.hint{margin:0 0 18px;color:#5f6368}"
                + "form{background:#fff;border:1px solid #dadce0;border-radius:10px;padding:14px;box-shadow:0 2px 12px rgba(60,64,67,.08)}"
                + "label{display:block;margin:0 0 7px;color:#3c4043;font-weight:650}input{box-sizing:border-box;width:100%;min-height:44px;border:1px solid #c8cdd2;border-radius:8px;padding:8px 10px;font:inherit;outline:none}"
                + "input:focus{border-color:#0b57d0;box-shadow:0 0 0 3px rgba(11,87,208,.12)}button{width:100%;margin-top:12px;min-height:42px;border:0;border-radius:8px;background:#0b57d0;color:#fff;font:inherit;font-weight:650}"
                + ".msg{margin:12px 0 0;padding:9px 10px;border-radius:8px;background:#e8f0fe;color:#174ea6;overflow-wrap:anywhere}"
                + ".sources{margin:18px 0 0;background:#fff;border:1px solid #dadce0;border-radius:10px;padding:14px}"
                + ".sources h2{margin:0 0 8px;font-size:15px;color:#3c4043}ul{margin:0;padding-left:20px}"
                + "li{margin:4px 0;overflow-wrap:anywhere;color:#5f6368}li.active{color:#0b57d0;font-weight:650}"
                + ".tag{display:inline-block;margin-left:6px;padding:1px 8px;border-radius:10px;background:#e8f0fe;font-size:12px;font-weight:400}"
                + "</style></head><body><main><h1>" + escape(pageTitle()) + "</h1>"
                + "<p class=\"hint\">" + escape(pageHint()) + "</p>"
                + "<form method=\"post\" action=\"" + PATH + "\"><label for=\"url\">" + escape(inputLabel()) + "</label>"
                + "<input id=\"url\" name=\"url\" type=\"url\" inputmode=\"url\" autocomplete=\"url\" placeholder=\"https://gh-proxy.com/\" autofocus>"
                + "<button type=\"submit\">" + escape(submitLabel()) + "</button>"
                + (!TextUtils.isEmpty(message) ? "<div class=\"msg\">" + escape(message) + "</div>" : "")
                + "</form>"
                + "<div class=\"sources\"><h2>" + escape(listTitle()) + "</h2><ul>" + list + "</ul></div>"
                + "</main></body></html>";
    }

    private String pageTitle() {
        return ResUtil.getString(R.string.setting_github_proxy_remote_title);
    }

    private String pageHint() {
        return ResUtil.getString(R.string.setting_github_proxy_remote_hint);
    }

    private String inputLabel() {
        return ResUtil.getString(R.string.setting_github_proxy_remote_input);
    }

    private String submitLabel() {
        return ResUtil.getString(R.string.setting_github_proxy_remote_submit);
    }

    private String listTitle() {
        return ResUtil.getString(R.string.setting_github_proxy_remote_list);
    }

    private String currentLabel() {
        return ResUtil.getString(R.string.setting_github_proxy_remote_current);
    }

    private String escape(String text) {
        if (TextUtils.isEmpty(text)) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
