package com.smartmeet.service.analysis;

import com.smartmeet.model.MeetingMinutes;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Exports a self-contained, offline-ready, interactive HTML5 meeting intelligence brief
 * featuring Obsidian Studio styling, checkable action items, timeline, keyword bars,
 * transcript search, and a light/print theme switcher.
 */
public class HtmlReportExporter {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] BAR_COLORS = {
            "#C96442",
            "#A85538",
            "#8A4B35",
            "#5E5D59",
            "#4A4945",
            "#7D7B73"
    };

    public String render(MeetingMinutes minutes, MeetingInsightReport report) {
        String title = nonEmpty(minutes != null ? minutes.getMeetingTitle() : null,
                report != null ? report.getMeetingTitle() : null, "智能会议洞察报告");
        String code = nonEmpty(minutes != null ? minutes.getMeetingCode() : null,
                minutes != null && minutes.getMeetingId() != null ? "MT-" + minutes.getMeetingId() : null, "-");
        String engine = nonEmpty(minutes != null ? minutes.getEngineType() : null, null, "LOCAL_WHISPER");
        String meetingTime = (minutes != null && minutes.getMeetingStartedAt() != null)
                ? minutes.getMeetingStartedAt().format(TS_FMT)
                : "-";
        String exportedAt = LocalDateTime.now().format(TS_FMT);
        String rawContent = (minutes != null && minutes.getContent() != null) ? minutes.getContent() : "";

        MeetingInsightReport safeReport = report != null
                ? report
                : new StructuredMinutesExtractor().analyzeText(title, rawContent);

        StringBuilder sb = new StringBuilder(12288);
        sb.append("<!DOCTYPE html>\n");
        sb.append("<html lang=\"zh-CN\">\n<head>\n");
        sb.append("<meta charset=\"UTF-8\">\n");
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        sb.append("<title>").append(escapeHtml(title)).append(" - 智会通 SmartMeet AI 洞察报告</title>\n");
        appendStyles(sb);
        sb.append("</head>\n<body>\n");
        sb.append("<div class=\"container\">\n");

        // Header Hero
        sb.append("  <header class=\"hero\">\n");
        sb.append("    <div class=\"hero-top\">\n");
        sb.append("      <div class=\"brand-pill\"><span class=\"brand-dot\"></span>智会通 SmartMeet · 离线 AI 会议洞察报告</div>\n");
        sb.append("      <div class=\"hero-actions no-print\">\n");
        sb.append("        <button class=\"btn\" onclick=\"toggleTheme()\" id=\"themeBtn\">切换深墨阅读视图</button>\n");
        sb.append("        <button class=\"btn btn-primary\" onclick=\"window.print()\">打印 / 另存为 PDF</button>\n");
        sb.append("      </div>\n");
        sb.append("    </div>\n");
        sb.append("    <h1 class=\"report-title\">").append(escapeHtml(title)).append("</h1>\n");
        sb.append("    <div class=\"meta-row\">\n");
        sb.append("      <span class=\"meta-chip mono\">编号 · ").append(escapeHtml(code)).append("</span>\n");
        sb.append("      <span class=\"meta-chip\">时间 · ").append(escapeHtml(meetingTime)).append("</span>\n");
        sb.append("      <span class=\"meta-chip chip-indigo\">转录引擎 · ").append(escapeHtml(engine)).append("</span>\n");
        sb.append("      <span class=\"meta-chip\">导出于 · ").append(escapeHtml(exportedAt)).append("</span>\n");
        sb.append("    </div>\n");
        sb.append("  </header>\n\n");

        // KPI Metrics Strip
        sb.append("  <section class=\"kpi-grid\">\n");
        appendKpiCard(sb, "纪要字数", String.valueOf(safeReport.getCharacterCount()), "有效文本字符", "kpi-indigo");
        appendKpiCard(sb, "待办行动项", String.valueOf(safeReport.getActionItemCount()), "支持勾选跟踪", "kpi-emerald");
        appendKpiCard(sb, "决议与打点", String.valueOf(safeReport.getTimelineEvents().size()),
                "含 " + safeReport.getBookmarkCount() + " 条实时打点", "kpi-amber");
        appendKpiCard(sb, "预计阅读时长", safeReport.getFormattedReadingTime(),
                safeReport.getSentenceCount() + " 个核心语句", "kpi-sky");
        sb.append("  </section>\n\n");

        // Executive Summary
        sb.append("  <section class=\"card summary-card\">\n");
        sb.append("    <div class=\"section-head\"><h2>核心摘要</h2><span class=\"badge badge-indigo\">TF 密度与关键句抽取</span></div>\n");
        List<String> summary = safeReport.getExecutiveSummary();
        if (summary.isEmpty()) {
            sb.append("    <p class=\"empty-hint\">当前会议纪要内容为空，暂无摘要可展示。</p>\n");
        } else {
            sb.append("    <ul class=\"summary-list\">\n");
            for (String sentence : summary) {
                sb.append("      <li>").append(escapeHtml(sentence)).append("</li>\n");
            }
            sb.append("    </ul>\n");
        }
        sb.append("  </section>\n\n");

        // Two-column main grid: Action Items + Keyword Distribution
        sb.append("  <div class=\"two-col\">\n");

        // Interactive Action Items
        sb.append("    <section class=\"card\">\n");
        sb.append("      <div class=\"section-head\">\n");
        sb.append("        <h2>待办行动项清单</h2>\n");
        sb.append("        <span class=\"badge badge-emerald\" id=\"actionProgress\">已完成 0 / ")
                .append(safeReport.getActionItemCount()).append("</span>\n");
        sb.append("      </div>\n");
        List<MeetingInsightReport.ActionItem> actions = safeReport.getActionItems();
        if (actions.isEmpty()) {
            sb.append("      <p class=\"empty-hint\">未检测到显式待办行动项，可在会议中使用「待办」一键打点。</p>\n");
        } else {
            sb.append("      <div class=\"progress-track\"><div class=\"progress-fill\" id=\"actionBar\"></div></div>\n");
            sb.append("      <div class=\"action-list\">\n");
            for (int i = 0; i < actions.size(); i++) {
                MeetingInsightReport.ActionItem item = actions.get(i);
                String priClass = priorityCssClass(item.getPriority());
                sb.append("        <label class=\"action-row\">\n");
                sb.append("          <input type=\"checkbox\" class=\"action-cb\" onchange=\"updateProgress()\">\n");
                sb.append("          <div class=\"action-body\">\n");
                sb.append("            <div class=\"action-text\">").append(escapeHtml(item.getDescription())).append("</div>\n");
                sb.append("            <div class=\"action-tags\">\n");
                sb.append("              <span class=\"mini-chip ").append(priClass).append("\">")
                        .append(escapeHtml(item.getPriority().getLabel())).append("</span>\n");
                sb.append("              <span class=\"mini-chip chip-slate\">负责 · ")
                        .append(escapeHtml(item.getOwner())).append("</span>\n");
                if (item.hasTimestamp()) {
                    sb.append("              <span class=\"mini-chip chip-amber mono\">")
                            .append(escapeHtml(item.getTimestamp())).append("</span>\n");
                }
                sb.append("              <span class=\"mini-chip chip-slate\">")
                        .append(escapeHtml(item.getSourceTag())).append("</span>\n");
                sb.append("            </div>\n");
                sb.append("          </div>\n");
                sb.append("        </label>\n");
            }
            sb.append("      </div>\n");
        }
        sb.append("    </section>\n\n");

        // Keyword Frequency Bars
        sb.append("    <section class=\"card\">\n");
        sb.append("      <div class=\"section-head\"><h2>高频主题词分布</h2><span class=\"badge badge-sky\">词频统计 Top ")
                .append(safeReport.getTopKeywords().size()).append("</span></div>\n");
        List<MeetingInsightReport.KeywordStat> keywords = safeReport.getTopKeywords();
        if (keywords.isEmpty()) {
            sb.append("      <p class=\"empty-hint\">暂无足够文本生成主题词频统计。</p>\n");
        } else {
            sb.append("      <div class=\"kw-list\">\n");
            for (int i = 0; i < keywords.size(); i++) {
                MeetingInsightReport.KeywordStat stat = keywords.get(i);
                int pct = Math.max(8, (int) Math.round(stat.getRatio() * 100.0));
                String color = BAR_COLORS[i % BAR_COLORS.length];
                sb.append("        <div class=\"kw-row\">\n");
                sb.append("          <div class=\"kw-label\">").append(escapeHtml(stat.getKeyword())).append("</div>\n");
                sb.append("          <div class=\"kw-track\"><div class=\"kw-bar\" style=\"width:")
                        .append(pct).append("%;background:").append(color).append(";\"></div></div>\n");
                sb.append("          <div class=\"kw-count mono\">").append(stat.getCount()).append(" 次</div>\n");
                sb.append("        </div>\n");
            }
            sb.append("      </div>\n");
        }
        sb.append("    </section>\n");
        sb.append("  </div>\n\n");

        // Decisions & Live Bookmarks Timeline
        sb.append("  <section class=\"card\">\n");
        sb.append("    <div class=\"section-head\"><h2>关键决议与打点时间轴</h2><span class=\"badge badge-amber\">")
                .append(safeReport.getTimelineEvents().size()).append(" 个节点</span></div>\n");
        List<MeetingInsightReport.TimelineEvent> events = safeReport.getTimelineEvents();
        if (events.isEmpty()) {
            sb.append("    <p class=\"empty-hint\">暂无显式会议决议或时间轴打点节点。</p>\n");
        } else {
            sb.append("    <div class=\"timeline\">\n");
            for (MeetingInsightReport.TimelineEvent ev : events) {
                String dotClass = eventDotClass(ev.getType());
                String badgeClass = eventBadgeClass(ev.getType());
                sb.append("      <div class=\"tl-item\">\n");
                sb.append("        <div class=\"tl-rail\"><span class=\"tl-dot ").append(dotClass).append("\"></span></div>\n");
                sb.append("        <div class=\"tl-content\">\n");
                sb.append("          <div class=\"tl-meta\">\n");
                sb.append("            <span class=\"tl-time mono\">").append(escapeHtml(ev.getTimestamp())).append("</span>\n");
                sb.append("            <span class=\"mini-chip ").append(badgeClass).append("\">")
                        .append(escapeHtml(ev.getType().getLabel())).append("</span>\n");
                sb.append("          </div>\n");
                sb.append("          <div class=\"tl-text\">").append(escapeHtml(ev.getText())).append("</div>\n");
                sb.append("        </div>\n");
                sb.append("      </div>\n");
            }
            sb.append("    </div>\n");
        }
        sb.append("  </section>\n\n");

        // Full Transcript with interactive search highlight
        sb.append("  <section class=\"card\">\n");
        sb.append("    <div class=\"section-head\">\n");
        sb.append("      <h2>会议纪要原文</h2>\n");
        sb.append("      <div class=\"search-box no-print\">\n");
        sb.append("        <input type=\"text\" id=\"transcriptSearch\" placeholder=\"输入关键词即时高亮...\" oninput=\"highlightTranscript()\">\n");
        sb.append("        <span class=\"search-count\" id=\"hitCount\"></span>\n");
        sb.append("      </div>\n");
        sb.append("    </div>\n");
        sb.append("    <pre class=\"transcript\" id=\"transcriptBody\">").append(escapeHtml(rawContent)).append("</pre>\n");
        sb.append("  </section>\n\n");

        sb.append("  <footer class=\"footer\">Generated offline by ")
                .append(escapeHtml(safeReport.getAnalyzerEngine()))
                .append(" / SmartMeet Editorial Studio</footer>\n");
        sb.append("</div>\n");

        appendScript(sb);
        sb.append("</body>\n</html>\n");
        return sb.toString();
    }

    private static void appendKpiCard(StringBuilder sb, String label, String value, String sub, String accentClass) {
        sb.append("    <div class=\"kpi-card ").append(accentClass).append("\">\n");
        sb.append("      <div class=\"kpi-label\">").append(escapeHtml(label)).append("</div>\n");
        sb.append("      <div class=\"kpi-value\">").append(escapeHtml(value)).append("</div>\n");
        sb.append("      <div class=\"kpi-sub\">").append(escapeHtml(sub)).append("</div>\n");
        sb.append("    </div>\n");
    }

    private static void appendStyles(StringBuilder sb) {
        sb.append("<style>\n");
        sb.append(":root {\n");
        sb.append("  --bg: #FAF9F5; --surface: #FFFFFF; --surface-alt: #F3F1EA; --ink: #141413;\n");
        sb.append("  --border: rgba(20,20,19,0.09); --border-strong: rgba(20,20,19,0.16);\n");
        sb.append("  --text: #141413; --text-sub: #5E5D59; --text-dim: #87867F;\n");
        sb.append("  --accent: #C96442; --accent-soft: #F9ECE7; --emerald: #2F6F56; --emerald-soft: #E8F2ED;\n");
        sb.append("  --amber: #855B19; --amber-soft: #F7F0E0; --rose: #A63A3A; --rose-soft: #FBECEB;\n");
        sb.append("  --slate: #4D7380; --slate-soft: #EBF1F3;\n");
        sb.append("}\n");
        sb.append("body.ink {\n");
        sb.append("  --bg: #141413; --surface: #1D1C1A; --surface-alt: #262522; --ink: #FAF9F5;\n");
        sb.append("  --border: rgba(250,249,245,0.10); --border-strong: rgba(250,249,245,0.20);\n");
        sb.append("  --text: #FAF9F5; --text-sub: #C6C3B9; --text-dim: #8E8C83;\n");
        sb.append("  --accent: #E08262; --accent-soft: rgba(201,100,66,0.18); --emerald: #67B795; --emerald-soft: rgba(47,111,86,0.24);\n");
        sb.append("  --amber: #E0B563; --amber-soft: rgba(166,114,31,0.22); --rose: #E58C8C; --rose-soft: rgba(181,51,51,0.24);\n");
        sb.append("  --slate: #8FB6C4; --slate-soft: rgba(77,115,128,0.22);\n");
        sb.append("}\n");
        sb.append("* { box-sizing: border-box; }\n");
        sb.append("body { margin: 0; font-family: 'Inter', 'Microsoft YaHei UI', 'PingFang SC', sans-serif; background: var(--bg); color: var(--text); line-height: 1.6; }\n");
        sb.append("h1, h2 { font-family: 'Newsreader', 'Georgia', 'Noto Serif SC', serif; font-weight: 500; letter-spacing: -0.02em; }\n");
        sb.append(".mono { font-family: 'JetBrains Mono', 'Cascadia Mono', 'Consolas', monospace; font-variant-numeric: tabular-nums; }\n");
        sb.append(".container { max-width: 1040px; margin: 0 auto; padding: 40px 24px 56px; }\n");
        sb.append(".hero { background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 28px 32px; margin-bottom: 16px; }\n");
        sb.append(".hero-top { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 16px; }\n");
        sb.append(".brand-pill { display: inline-flex; align-items: center; gap: 8px; font-size: 12px; font-weight: 600; color: var(--text-sub); background: var(--surface-alt); border: 1px solid var(--border); padding: 4px 12px; border-radius: 999px; }\n");
        sb.append(".brand-dot { width: 7px; height: 7px; border-radius: 50%; background: var(--accent); display: inline-block; }\n");
        sb.append(".hero-actions { display: flex; gap: 8px; }\n");
        sb.append(".btn { border: 1px solid var(--border-strong); background: var(--surface-alt); color: var(--text); padding: 8px 14px; border-radius: 8px; font-size: 12.5px; cursor: pointer; font-weight: 500; transition: all 220ms cubic-bezier(0.16, 1, 0.3, 1); }\n");
        sb.append(".btn:hover { background: var(--border); }\n");
        sb.append(".btn-primary { background: var(--accent); color: #FAF9F5; border-color: var(--accent); }\n");
        sb.append(".btn-primary:hover { background: #B55636; border-color: #B55636; }\n");
        sb.append(".report-title { margin: 0 0 14px; font-size: 32px; line-height: 1.2; text-wrap: balance; }\n");
        sb.append(".meta-row { display: flex; gap: 8px; flex-wrap: wrap; }\n");
        sb.append(".meta-chip { font-size: 12px; padding: 3px 10px; border-radius: 6px; background: var(--surface-alt); border: 1px solid var(--border); color: var(--text-sub); }\n");
        sb.append(".kpi-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }\n");
        sb.append(".kpi-card { background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 16px 20px; }\n");
        sb.append(".kpi-label { font-size: 12px; color: var(--text-sub); }\n");
        sb.append(".kpi-value { font-family: 'Newsreader', 'Georgia', serif; font-size: 30px; font-weight: 500; margin: 4px 0 2px; font-variant-numeric: tabular-nums; color: var(--text); }\n");
        sb.append(".kpi-indigo .kpi-value { color: var(--accent); }\n");
        sb.append(".kpi-emerald .kpi-value { color: var(--emerald); }\n");
        sb.append(".kpi-amber .kpi-value { color: var(--amber); }\n");
        sb.append(".kpi-sky .kpi-value { color: var(--slate); }\n");
        sb.append(".kpi-sub { font-size: 11.5px; color: var(--text-dim); }\n");
        sb.append(".card { background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 20px 24px; margin-bottom: 16px; }\n");
        sb.append(".summary-card { background: var(--surface-alt); border-color: var(--border-strong); }\n");
        sb.append(".section-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; margin-bottom: 14px; flex-wrap: wrap; }\n");
        sb.append(".section-head h2 { margin: 0; font-size: 20px; }\n");
        sb.append(".badge { font-size: 11px; font-weight: 600; padding: 3px 9px; border-radius: 6px; border: 1px solid transparent; }\n");
        sb.append(".badge-indigo { background: var(--accent-soft); color: var(--accent); }\n");
        sb.append(".badge-emerald { background: var(--emerald-soft); color: var(--emerald); }\n");
        sb.append(".badge-amber { background: var(--amber-soft); color: var(--amber); }\n");
        sb.append(".badge-sky { background: var(--slate-soft); color: var(--slate); }\n");
        sb.append(".summary-list { margin: 0; padding-left: 18px; color: var(--text); } .summary-list li { margin-bottom: 8px; }\n");
        sb.append(".two-col { display: grid; grid-template-columns: 1.25fr 0.75fr; gap: 16px; }\n");
        sb.append(".progress-track { height: 5px; border-radius: 999px; background: var(--surface-alt); overflow: hidden; margin-bottom: 12px; }\n");
        sb.append(".progress-fill { height: 100%; width: 0%; background: var(--emerald); transition: width 260ms cubic-bezier(0.16, 1, 0.3, 1); }\n");
        sb.append(".action-list { display: flex; flex-direction: column; gap: 8px; }\n");
        sb.append(".action-row { display: flex; gap: 10px; align-items: flex-start; padding: 12px 14px; border-radius: 8px; background: var(--bg); border: 1px solid var(--border); cursor: pointer; transition: border-color 220ms cubic-bezier(0.16, 1, 0.3, 1); }\n");
        sb.append(".action-row:hover { border-color: var(--border-strong); }\n");
        sb.append(".action-cb { margin-top: 4px; accent-color: var(--accent); width: 15px; height: 15px; }\n");
        sb.append(".action-row.done .action-text { text-decoration: line-through; opacity: 0.5; }\n");
        sb.append(".action-text { font-size: 13.5px; margin-bottom: 6px; }\n");
        sb.append(".action-tags { display: flex; gap: 6px; flex-wrap: wrap; }\n");
        sb.append(".mini-chip { font-size: 11px; padding: 2px 7px; border-radius: 5px; font-weight: 600; }\n");
        sb.append(".chip-indigo { background: var(--accent-soft); color: var(--accent); }\n");
        sb.append(".chip-emerald { background: var(--emerald-soft); color: var(--emerald); }\n");
        sb.append(".chip-amber { background: var(--amber-soft); color: var(--amber); }\n");
        sb.append(".chip-rose { background: var(--rose-soft); color: var(--rose); }\n");
        sb.append(".chip-sky { background: var(--slate-soft); color: var(--slate); }\n");
        sb.append(".chip-slate { background: var(--surface-alt); color: var(--text-sub); }\n");
        sb.append(".kw-list { display: flex; flex-direction: column; gap: 12px; }\n");
        sb.append(".kw-row { display: grid; grid-template-columns: 96px 1fr 48px; gap: 10px; align-items: center; }\n");
        sb.append(".kw-label { font-size: 12.5px; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }\n");
        sb.append(".kw-track { height: 8px; border-radius: 999px; background: var(--surface-alt); overflow: hidden; }\n");
        sb.append(".kw-bar { height: 100%; border-radius: 999px; }\n");
        sb.append(".kw-count { font-size: 12px; color: var(--text-sub); text-align: right; }\n");
        sb.append(".timeline { display: flex; flex-direction: column; gap: 10px; }\n");
        sb.append(".tl-item { display: flex; gap: 12px; align-items: flex-start; }\n");
        sb.append(".tl-rail { width: 14px; display: flex; justify-content: center; padding-top: 8px; }\n");
        sb.append(".tl-dot { width: 8px; height: 8px; border-radius: 50%; }\n");
        sb.append(".dot-amber { background: #A6721F; } .dot-emerald { background: #2F6F56; } .dot-indigo { background: #C96442; } .dot-sky { background: #4D7380; }\n");
        sb.append(".tl-content { flex: 1; background: var(--bg); border: 1px solid var(--border); border-radius: 8px; padding: 10px 14px; }\n");
        sb.append(".tl-meta { display: flex; gap: 8px; align-items: center; margin-bottom: 4px; }\n");
        sb.append(".tl-time { font-size: 12px; font-weight: 600; color: var(--accent); }\n");
        sb.append(".tl-text { font-size: 13.5px; }\n");
        sb.append(".search-box { display: flex; align-items: center; gap: 8px; }\n");
        sb.append(".search-box input { background: var(--bg); border: 1px solid var(--border-strong); color: var(--text); border-radius: 8px; padding: 6px 10px; font-size: 12.5px; width: 220px; }\n");
        sb.append(".search-box input:focus { outline: none; border-color: var(--accent); }\n");
        sb.append(".search-count { font-size: 12px; color: var(--text-sub); }\n");
        sb.append(".transcript { margin: 0; white-space: pre-wrap; word-break: break-word; font-family: inherit; font-size: 13.5px; background: var(--bg); border: 1px solid var(--border); border-radius: 8px; padding: 16px 18px; line-height: 1.75; }\n");
        sb.append("mark { background: rgba(201,100,66,0.20); color: inherit; border-bottom: 1.5px solid var(--accent); border-radius: 2px; padding: 0 2px; }\n");
        sb.append(".empty-hint { color: var(--text-dim); font-size: 13px; margin: 4px 0; }\n");
        sb.append(".footer { text-align: center; font-size: 12px; color: var(--text-dim); margin-top: 28px; }\n");
        sb.append("@media (max-width: 780px) { .kpi-grid { grid-template-columns: repeat(2, 1fr); } .two-col { grid-template-columns: 1fr; } }\n");
        sb.append("@media print {\n");
        sb.append("  body, body.ink { --bg:#FFFFFF; --surface:#FFFFFF; --surface-alt:#F7F6F2; --border:#DDDAD0; --text:#141413; --text-sub:#4F4E4A; --text-dim:#78766E; }\n");
        sb.append("  .no-print { display: none !important; } .card, .hero, .kpi-card { break-inside: avoid; }\n");
        sb.append("}\n");
        sb.append("</style>\n");
    }

    private static void appendScript(StringBuilder sb) {
        sb.append("<script>\n");
        sb.append("const rawTranscript = document.getElementById('transcriptBody').textContent;\n");
        sb.append("function toggleTheme() {\n");
        sb.append("  const dark = document.body.classList.toggle('ink');\n");
        sb.append("  document.getElementById('themeBtn').textContent = dark ? '切换暖纸日间视图' : '切换深墨阅读视图';\n");
        sb.append("}\n");
        sb.append("function updateProgress() {\n");
        sb.append("  const boxes = document.querySelectorAll('.action-cb');\n");
        sb.append("  let done = 0;\n");
        sb.append("  boxes.forEach(cb => { cb.closest('.action-row').classList.toggle('done', cb.checked); if (cb.checked) done++; });\n");
        sb.append("  const lbl = document.getElementById('actionProgress');\n");
        sb.append("  if (lbl) lbl.textContent = '已完成 ' + done + ' / ' + boxes.length;\n");
        sb.append("  const bar = document.getElementById('actionBar');\n");
        sb.append("  if (bar) bar.style.width = (boxes.length ? Math.round(done * 100 / boxes.length) : 0) + '%';\n");
        sb.append("}\n");
        sb.append("function escHtml(s) { return s.replace(/[&<>\"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;',\"'\":'&#39;'}[m])); }\n");
        sb.append("function highlightTranscript() {\n");
        sb.append("  const q = (document.getElementById('transcriptSearch').value || '').trim();\n");
        sb.append("  const el = document.getElementById('transcriptBody');\n");
        sb.append("  const cnt = document.getElementById('hitCount');\n");
        sb.append("  if (!q) { el.textContent = rawTranscript; cnt.textContent = ''; return; }\n");
        sb.append("  const terms = q.split(/\\s+/).filter(Boolean).map(t => t.replace(/[.*+?^${}()|[\\]\\\\]/g, '\\\\$&'));\n");
        sb.append("  const re = new RegExp('(' + terms.join('|') + ')', 'gi');\n");
        sb.append("  let hits = 0;\n");
        sb.append("  el.innerHTML = escHtml(rawTranscript).replace(re, m => { hits++; return '<mark>' + m + '</mark>'; });\n");
        sb.append("  cnt.textContent = hits + ' 处命中';\n");
        sb.append("}\n");
        sb.append("</script>\n");
    }

    private static String priorityCssClass(MeetingInsightReport.Priority p) {
        if (p == MeetingInsightReport.Priority.HIGH) {
            return "chip-rose";
        }
        if (p == MeetingInsightReport.Priority.MEDIUM) {
            return "chip-indigo";
        }
        return "chip-slate";
    }

    private static String eventDotClass(MeetingInsightReport.EventType type) {
        if (type == MeetingInsightReport.EventType.BOOKMARK_ACTION) {
            return "dot-emerald";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT || type == MeetingInsightReport.EventType.HIGHLIGHT) {
            return "dot-amber";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_DECISION) {
            return "dot-indigo";
        }
        return "dot-sky";
    }

    private static String eventBadgeClass(MeetingInsightReport.EventType type) {
        if (type == MeetingInsightReport.EventType.BOOKMARK_ACTION) {
            return "chip-emerald";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_HIGHLIGHT || type == MeetingInsightReport.EventType.HIGHLIGHT) {
            return "chip-amber";
        }
        if (type == MeetingInsightReport.EventType.BOOKMARK_DECISION) {
            return "chip-indigo";
        }
        return "chip-sky";
    }

    private static String nonEmpty(String primary, String secondary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        if (secondary != null && !secondary.isBlank()) {
            return secondary.trim();
        }
        return fallback;
    }

    public static String escapeHtml(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&':
                    out.append("&amp;");
                    break;
                case '<':
                    out.append("&lt;");
                    break;
                case '>':
                    out.append("&gt;");
                    break;
                case '"':
                    out.append("&quot;");
                    break;
                case '\'':
                    out.append("&#39;");
                    break;
                default:
                    out.append(c);
                    break;
            }
        }
        return out.toString();
    }
}
