// The look of every Pettis email.
// Feature: Notifications.
package com.pettis.notifications.external;

import org.springframework.web.util.HtmlUtils;

/** The look of every Pettis email: one title, a short message and one button. Also builds the plain-text version. */
final class MailTemplates {

    private MailTemplates() {}

    static String html(String firstName, String title, String body, String buttonLabel, String url,
                       String settingsUrl) {
        String text = HtmlUtils.htmlEscape(body == null ? "" : body).replace("\n", "<br>");
        String button = url == null || url.isBlank() ? "" : """
                    <p style="margin:24px 0"><a href="%s" style="display:inline-block;background:#1f6b45;color:#ffffff;padding:14px 22px;border-radius:12px;text-decoration:none;font-weight:bold">%s</a></p>
                """.formatted(HtmlUtils.htmlEscape(url), HtmlUtils.htmlEscape(buttonLabel));
        return """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:0 auto;color:#1e293b;font-size:16px;line-height:1.5">
                  <div style="background:#185537;color:#ffffff;padding:18px 24px;border-radius:16px 16px 0 0">
                    <strong style="font-size:20px">Pettis</strong>
                  </div>
                  <div style="border:1px solid #dcf1e4;border-top:0;padding:24px;border-radius:0 0 16px 16px">
                    <h1 style="font-size:20px;margin:0 0 12px">%s</h1>
                    <p>Hi %s,</p>
                    <p>%s</p>
                %s
                    <p style="font-size:13px;color:#64748b">You can turn these emails off in your <a href="%s" style="color:#1f6b45">Pettis settings</a>.</p>
                  </div>
                </div>
                """.formatted(HtmlUtils.htmlEscape(title), HtmlUtils.htmlEscape(firstName), text, button,
                HtmlUtils.htmlEscape(settingsUrl));
    }

    static String text(String firstName, String title, String body, String url, String settingsUrl) {
        StringBuilder b = new StringBuilder();
        b.append(title).append("\n\nHi ").append(firstName).append(",\n\n").append(body == null ? "" : body);
        if (url != null && !url.isBlank()) {
            b.append("\n\nOpen Pettis: ").append(url);
        }
        return b.append("\n\nTurn these emails off in your settings: ").append(settingsUrl).append('\n').toString();
    }
}
