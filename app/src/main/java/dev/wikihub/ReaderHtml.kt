package dev.wikihub

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

data class ReaderColors(
    val background: Color,
    val foreground: Color,
    val muted: Color,
    val link: Color,
    val border: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceLowest: Color,
)

private fun Color.css(): String = String.format("#%06X", 0xFFFFFF and toArgb())

object ReaderHtml {
    private val scriptTag = Regex("""(?is)<script[^>]*>.*?</script>""")
    private val onAttrDouble = Regex("""(?i)\son[a-z]+\s*=\s*"[^"]*"""")
    private val onAttrSingle = Regex("""(?i)\son[a-z]+\s*=\s*'[^']*'""")
    private val imgTag = Regex("""<img\b(?![^>]*\bloading\s*=)""", RegexOption.IGNORE_CASE)

    private fun attr(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    fun build(
        raw: String,
        colors: ReaderColors,
        media: Wiki.Media? = null,
    ): String {
        val body =
            raw
                .replace("src=\"//", "src=\"https://")
                .replace("srcset=\"//", "srcset=\"https://")
                .replace("poster=\"//", "poster=\"https://")
                .replace(scriptTag, "")
                .replace(onAttrDouble, "")
                .replace(onAttrSingle, "")
                .replace(imgTag, "<img loading=\"lazy\"")
        val scheme = if (colors.background.luminance() < 0.5f) "dark" else "light"
        val skinTheme =
            if (scheme == "dark") "skin-theme-clientpref-night" else "skin-theme-clientpref-day"
        val mediaHtml =
            when (media?.type) {
                "video" ->
                    """<div class="commons-media-card video-card" data-media-type="video" data-media-url="${attr(
                        media.full,
                    )}" data-media-title="${attr(
                        media.title,
                    )}">${if (media.src.isNotBlank()) {
                        """<img src="${attr(
                            media.src,
                        )}" alt="${attr(media.title)}">"""
                    } else {
                        ""
                    }}<div class="media-play">&#9654;</div></div>"""
                "audio" ->
                    """<div class="commons-media-card audio-card"><audio controls src="${attr(media.full)}"></audio></div>"""
                "image" ->
                    """<div class="commons-media-card"><img src="${attr(
                        media.src,
                    )}" data-full-url="${attr(media.full)}" alt="${attr(media.title)}" loading="eager"></div>"""
                else -> ""
            }
        return """
<!DOCTYPE html>
<html class="$skinTheme"><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
<style>
:root {
  color-scheme: $scheme;
  --bg: ${colors.background.css()};
  --fg: ${colors.foreground.css()};
  --muted: ${colors.muted.css()};
  --link: ${colors.link.css()};
  --border: ${colors.border.css()};
  --surface: ${colors.surface.css()};
  --surface-high: ${colors.surfaceHigh.css()};
  --surface-lowest: ${colors.surfaceLowest.css()};
  --color-base: var(--fg);
  --color-emphasized: var(--fg);
  --color-neutral: var(--fg);
  --color-subtle: var(--muted);
  --color-placeholder: var(--muted);
  --color-progressive: var(--link);
  --color-progressive--hover: var(--link);
  --color-link: var(--link);
  --color-success: var(--link);
  --color-warning: var(--fg);
  --color-error: var(--link);
  --color-destructive: var(--link);
  --border-color-base: var(--border);
  --border-color-subtle: var(--border);
  --border-color-muted: var(--border);
  --border-color-interactive: var(--border);
  --border-color-interactive--hover: var(--link);
  --border-color-progressive: var(--border);
  --border-color-success: var(--border);
  --border-color-notice: var(--border);
  --border-color-warning: var(--border);
  --border-color-error: var(--border);
  --background-color-base: var(--bg);
  --background-color-neutral: var(--surface);
  --background-color-neutral-subtle: var(--surface-high);
  --background-color-interactive: var(--surface-high);
  --background-color-interactive-subtle: var(--surface-high);
  --background-color-success: var(--surface-high);
  --background-color-success-subtle: var(--surface-high);
  --background-color-warning: var(--surface-high);
  --background-color-warning-subtle: var(--surface-high);
  --background-color-error: var(--surface-high);
  --background-color-error-subtle: var(--surface-high);
  --background-color-progressive: var(--link);
  --background-color-progressive-subtle: var(--surface-high);
  --background-color-notice: var(--surface-high);
}
* { box-sizing: border-box; }
html, body {
  margin: 0; padding: 0; background: var(--bg); color: var(--fg);
  -webkit-text-size-adjust: 100%; -webkit-tap-highlight-color: transparent;
}
body {
  font-family: Roboto, "Noto Sans", -apple-system, sans-serif;
  font-size: 16px; line-height: 1.62; padding: 4px 18px 56px;
  overflow-wrap: break-word;
}
.commons-media-card {
  margin: 0 0 1.2em; border-radius: 14px; overflow: hidden;
  background: var(--surface); border: 1px solid var(--border); position: relative;
}
.commons-media-card img {
  display: block; width: 100%; height: auto; max-height: 640px; object-fit: contain;
  background: var(--surface-lowest);
}
.commons-media-card.video-card { background: #000; cursor: pointer; }
.commons-media-card .media-play {
  position: absolute; left: 50%; top: 50%; transform: translate(-50%, -50%);
  width: 56px; height: 56px; border-radius: 50%; background: rgba(0, 0, 0, 0.62);
  color: #fff; display: flex; align-items: center; justify-content: center;
  font-size: 24px; padding-left: 3px; pointer-events: none;
}
.commons-media-card.audio-card { padding: 12px; }
.commons-media-card audio { width: 100%; display: block; }
a { color: var(--link); text-decoration: none; }
a:active { opacity: 0.55; }
button, input[type="button"], input[type="submit"], select, textarea {
  background: var(--surface-high) !important; color: var(--fg) !important;
  border: 1px solid var(--border) !important; border-radius: 8px;
}
p { margin: 0 0 0.95em; }
img { max-width: 100%; height: auto; }
.mw-parser-output img, .commons-media-card img, .category-page img { opacity: 0; transition: opacity 0.18s ease; }
img.wh-loaded { opacity: 1 !important; }
video { max-width: 100%; height: auto; border-radius: 10px; background: #000; }

.category-page { margin: 1.2em 0; }
.category-list {
  border: 1px solid var(--border); border-radius: 14px; background: var(--surface);
  overflow: hidden;
}
.category-member {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 12px 14px; border-bottom: 1px solid var(--border);
  color: var(--fg); text-decoration: none;
}
.category-member:last-child { border-bottom: none; }
.category-member:active { background: var(--surface-lowest); }
.category-member-main {
  display: flex; align-items: center; gap: 12px; min-width: 0; flex: 1 1 auto;
}
.category-thumb {
  width: 48px; height: 48px; object-fit: cover; border-radius: 8px;
  background: var(--surface-high); flex: 0 0 auto;
}
.category-member-title {
  color: var(--link); font-size: 0.95em; overflow-wrap: anywhere;
}
.category-member-kind { color: var(--muted); font-size: 0.78em; flex: 0 0 auto; }
video::-webkit-media-controls-fullscreen-button { display: none !important; }
.video-shell {
  position: relative; display: block; width: fit-content;
  max-width: 100%; margin: 0.5em auto;
}
.video-shell video { display: block; margin: 0 auto; }
.video-fs-btn {
  position: absolute; top: 8px; right: 8px; width: 34px; height: 34px; border-radius: 50%;
  border: none; padding: 0; background: rgba(0, 0, 0, 0.55); color: #fff;
  display: flex; align-items: center; justify-content: center; cursor: pointer; z-index: 2;
  -webkit-tap-highlight-color: transparent;
}
figure, .thumb, .thumbinner, .gallerybox { max-width: 100%; margin-left: auto; margin-right: auto; }
figure { margin: 1em auto; }
figure img, .thumbimage, .thumbinner img, .gallerybox img,
.mw-parser-output .infobox img, .mw-parser-output .portable-infobox img {
  display: block; margin-left: auto; margin-right: auto;
}
figure img, .thumbimage { border-radius: 10px; }
figcaption, .thumbcaption {
  font-size: 0.84em; line-height: 1.4; color: var(--muted); padding-top: 0.35em;
}
.mw-parser-output .tright, .mw-parser-output .tleft,
.mw-parser-output .thumb.tright, .mw-parser-output .thumb.tleft,
.mw-parser-output .mw-halign-left, .mw-parser-output .mw-halign-right,
.mw-parser-output figure.mw-halign-left, .mw-parser-output figure.mw-halign-right {
  float: none !important; margin: 1em auto !important; max-width: 100%;
}

/* Headings */
.mw-parser-output .wh-heading {
  display: flex; align-items: center; gap: 12px; cursor: pointer; user-select: none;
  margin: 0; padding: 0; -webkit-tap-highlight-color: transparent;
}
.mw-parser-output .wh-heading.wh-h2 {
  margin: 1.8em 0 0.6em; padding-top: 0.65em; border-top: 1px solid var(--border);
}
.mw-parser-output .wh-heading.wh-h3 { margin: 1.35em 0 0.4em; }
.mw-parser-output .wh-heading.wh-h4,
.mw-parser-output .wh-heading.wh-h5,
.mw-parser-output .wh-heading.wh-h6 { margin: 1.05em 0 0.3em; }
.mw-parser-output .wh-heading h1,
.mw-parser-output .wh-heading h2,
.mw-parser-output .wh-heading h3,
.mw-parser-output .wh-heading h4,
.mw-parser-output .wh-heading h5,
.mw-parser-output .wh-heading h6 {
  margin: 0; flex: 1 1 auto; min-width: 0; line-height: 1.3;
  font-weight: 600; color: var(--fg); letter-spacing: -0.01em;
}
.mw-parser-output .wh-heading.wh-h2 h2,
.mw-parser-output h2.wh-heading { font-size: 1.5em !important; font-weight: 700 !important; }
.mw-parser-output .wh-heading.wh-h3 h3,
.mw-parser-output h3.wh-heading { font-size: 1.2em !important; font-weight: 600 !important; }
.mw-parser-output .wh-heading.wh-h4 h4,
.mw-parser-output h4.wh-heading { font-size: 1.06em !important; font-weight: 600 !important; }
.mw-parser-output .wh-heading.wh-h5 h5,
.mw-parser-output h5.wh-heading,
.mw-parser-output .wh-heading.wh-h6 h6,
.mw-parser-output h6.wh-heading { font-size: 1em !important; font-weight: 600 !important; }
.mw-parser-output .wh-heading::after {
  content: ""; display: block; flex: 0 0 auto; width: 8px; height: 8px;
  border-right: 2px solid var(--muted); border-bottom: 2px solid var(--muted);
  transform: rotate(-45deg); transition: transform 0.18s cubic-bezier(0.2, 0, 0, 1);
}
.mw-parser-output .wh-heading.open::after { transform: rotate(45deg); }
.mw-parser-output .section-body { padding-bottom: 0.2em; }

/* Tables, styled as native cards */
.mw-parser-output table {
  width: 100% !important; min-width: 100% !important; max-width: none !important;
  display: table !important; float: none !important;
  margin-left: auto !important; margin-right: auto !important;
}
.mw-parser-output .table-wrap {
  width: 100% !important; max-width: 100% !important; box-sizing: border-box;
  margin: 1.2em 0; border-radius: 14px; border: 1px solid var(--border);
  background: var(--surface); overflow-x: auto; overflow-y: hidden;
  -webkit-overflow-scrolling: touch;
}
.mw-parser-output .table-wrap table {
  margin: 0; width: 100% !important; min-width: 100% !important; max-width: none !important;
  display: table !important; float: none !important;
  border-collapse: collapse; border-spacing: 0;
  background: transparent !important; font-size: 0.9em;
}
.mw-parser-output .table-wrap caption {
  caption-side: top; text-align: left; padding: 11px 14px 9px;
  color: var(--fg) !important; font-weight: 600 !important; font-size: 0.95em;
  background: var(--surface-high) !important; border-bottom: 1px solid var(--border);
}
.mw-parser-output .table-wrap tr::before {
  background: var(--surface-high) !important; color: var(--muted) !important;
  border: none !important; border-bottom: 1px solid var(--border) !important;
  padding: 11px 10px !important;
}
.mw-parser-output .table-wrap tbody tr:nth-child(even)::before {
  background: var(--surface-lowest) !important;
}
.mw-parser-output .table-wrap tr:last-child::before { border-bottom: none !important; }
.mw-parser-output .table-wrap th,
.mw-parser-output .table-wrap td {
  border: none !important; border-bottom: 1px solid var(--border) !important;
  padding: 11px 14px !important; text-align: left; vertical-align: top;
  background: transparent !important; color: var(--fg);
}
.mw-parser-output .table-wrap th {
  background: var(--surface-high) !important; font-weight: 600; white-space: nowrap;
}
.mw-parser-output .table-wrap tbody tr:nth-child(even) td {
  background: var(--surface-lowest) !important;
}
.mw-parser-output .table-wrap tr:last-child td,
.mw-parser-output .table-wrap tr:last-child th { border-bottom: none !important; }

/* Infoboxes, styled as native cards */
.mw-parser-output .infobox, .mw-parser-output .infobox_v2,
.mw-parser-output .infobox_v3, .mw-parser-output .portable-infobox {
  float: none !important; width: 100% !important; max-width: 100% !important;
  margin: 1.3em 0; font-size: 0.9em; background: var(--surface) !important;
  border: 1px solid var(--border); border-radius: 14px; padding: 10px 12px;
  overflow: hidden; color: var(--fg);
}
.mw-parser-output .infobox table, .mw-parser-output .infobox_v2 table,
.mw-parser-output .infobox_v3 table, .mw-parser-output .portable-infobox table {
  width: 100% !important; min-width: 100% !important; max-width: none !important;
  display: table !important; float: none !important;
  border-collapse: collapse; background: transparent !important;
}
.mw-parser-output .infobox td, .mw-parser-output .infobox th,
.mw-parser-output .portable-infobox td, .mw-parser-output .portable-infobox th {
  border: none !important; border-bottom: 1px solid var(--border) !important;
  padding: 7px 8px !important; background: transparent !important;
  vertical-align: top; text-align: left;
}
.mw-parser-output .infobox tr:last-child td, .mw-parser-output .infobox tr:last-child th,
.mw-parser-output .portable-infobox tr:last-child td,
.mw-parser-output .portable-infobox tr:last-child th { border-bottom: none !important; }
.mw-parser-output .infobox img, .mw-parser-output .portable-infobox img { border-radius: 8px; }

/* Portals and current events */
.mw-parser-output .p-current-events-main {
  display: block !important; margin: 0 !important;
}
.mw-parser-output .p-current-events-events,
.mw-parser-output .p-current-events-calside {
  display: block !important; width: 100% !important; max-width: 100% !important;
  flex: none !important; margin: 0 0 1em !important;
}
.mw-parser-output [class*="portal-column-"] {
  float: none !important; width: 100% !important; max-width: 100% !important;
}
.mw-parser-output .p-current-events-news-browser,
.mw-parser-output .p-current-events-headlines,
.mw-parser-output .p-current-events-calendar,
.mw-parser-output .current-events-main,
.mw-parser-output .current-events-sidebar,
.mw-parser-output .current-events-sidebar-header,
.mw-parser-output .current-events-sidebar-about {
  width: 100% !important; max-width: 100% !important; box-sizing: border-box;
  background: var(--surface) !important; color: var(--fg) !important;
  border: 1px solid var(--border) !important; border-radius: 14px !important;
  overflow: hidden;
}
.mw-parser-output .p-current-events-news-browser {
  display: flex; flex-wrap: wrap; align-items: center; padding: 10px 12px !important;
}
.mw-parser-output .p-current-events-news-browser ul { margin: 0; }
.mw-parser-output .p-current-events-headlines h2,
.mw-parser-output .p-current-events-headlines .mw-heading2,
.mw-parser-output .current-events-heading,
.mw-parser-output .current-events-calendar caption,
.mw-parser-output .p-current-events-calendar > div,
.mw-parser-output .current-events-sidebar > div:not(.mw-collapsible-content) {
  background: var(--surface-high) !important; color: var(--fg) !important;
  border-color: var(--border) !important;
}
.mw-parser-output .current-events-heading {
  display: flex; flex-wrap: wrap; align-items: center; gap: 6px;
  border-radius: 8px; padding: 6px 10px;
}
.mw-parser-output .current-events-nav a {
  background: var(--surface-high) !important; color: var(--link) !important;
  border-radius: 8px;
}
.mw-parser-output .current-events-nav { max-width: 100% !important; }

/* Wikisource header and navigation templates */
.mw-parser-output #ws-data,
.mw-parser-output .mw-slot-header,
.mw-parser-output mediainfoview { display: none !important; }
.mw-parser-output .wst-header-mainblock {
  display: flex; align-items: center; margin: 1em 0 0.5em !important;
  padding: 10px 12px !important; border: 1px solid var(--border) !important;
  border-radius: 14px; background: var(--surface) !important; color: var(--fg) !important;
}
.mw-parser-output .wst-header-pretitle {
  display: block; font-size: 0.82em; color: var(--muted) !important;
}
.mw-parser-output .wst-header-title-text {
  font-size: 1.22em; font-weight: 700 !important; color: var(--fg) !important;
}
.mw-parser-output .wst-header-notes {
  display: block !important; width: auto !important;
  margin: 0 0 1em !important; padding: 10px 12px !important;
  border: 1px solid var(--border) !important; border-radius: 14px;
  background: var(--surface) !important; color: var(--muted) !important;
  font-size: 0.88em; line-height: 1.5;
}
.mw-parser-output .wst-header-notes p { margin: 0.4em 0 0; }
.mw-parser-output .plainSister {
  float: none !important; width: auto !important; margin: 0 0 6px !important;
  padding: 0 !important; border: none !important; background: transparent !important;
  color: var(--muted) !important; font-size: 0.9em !important;
  list-style: none !important;
}
.mw-parser-output .plainSister img { border-radius: 3px; }
.mw-parser-output .wst-header-back,
.mw-parser-output .wst-header-forward { color: var(--link) !important; }

.mw-parser-output .mw-editsection, #toc, .toc, .navbox, .vertical-navbox,
.mw-parser-output .sistersitebox, .mw-parser-output .side-box, .mw-parser-output .portalbox {
  display: none !important;
}
.mw-parser-output .mw-references-wrap { font-size: 0.86em; color: var(--muted); }
.mw-parser-output .mw-references-wrap a { color: var(--link); }
.mw-parser-output .reference { font-size: 0.78em; vertical-align: super; }
.mw-parser-output .gallery { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; padding: 0; margin: 1em 0; }
.mw-parser-output .gallerybox { width: auto !important; }
.mw-parser-output .gallerybox .thumb { margin: 0; }
.mw-parser-output .hatnote, .mw-parser-output .dablink {
  font-style: italic; color: var(--muted); font-size: 0.9em;
}
.mw-parser-output .mw-empty-elt { display: none; }
.mw-parser-output .thumbinner { width: auto !important; max-width: 100%; background: transparent !important; }
.mw-parser-output .thumbimage { max-width: 100%; height: auto; }
.mw-parser-output dl, .mw-parser-output dd { margin-left: 0; }
.mw-parser-output ul, .mw-parser-output ol { padding-left: 1.4em; }
.mw-parser-output .plainlist ul, .mw-parser-output .hlist ul { padding-left: 0; list-style: none; }
.mw-parser-output code, .mw-parser-output pre {
  font-family: monospace; font-size: 0.9em; background: var(--surface);
  border-radius: 6px;
}
.mw-parser-output code { padding: 1px 4px; }
.mw-parser-output pre { white-space: pre-wrap; overflow-x: auto; padding: 10px 12px; }
</style>
</head>
<body>
$mediaHtml
$body
<script>$JS</script>
</body></html>
            """.trimIndent()
    }

    val JS: String =
        """
(function () {
  var root = document.querySelector('.mw-parser-output') || document.body;

  function headingIn(node) {
    if (!node || node.nodeType !== 1) return null;
    if (/^H[1-6]$/.test(node.tagName)) return node;
    if (node.classList && node.classList.contains('mw-heading')) {
      return node.querySelector('h1,h2,h3,h4,h5,h6');
    }
    return null;
  }

  var nodes = Array.prototype.slice.call(root.childNodes);
  var open = [];
  nodes.forEach(function (node) {
    var h = headingIn(node);
    if (h) {
      var level = parseInt(h.tagName.substring(1), 10) || 2;
      while (open.length && open[open.length - 1].level >= level) open.pop();
      var block = (node.classList && node.classList.contains('mw-heading')) ? node : h;
      var label = (h.textContent || '').replace(/\s+/g, ' ').trim();
      if (!label) {
        if (block.parentNode) block.parentNode.removeChild(block);
        return;
      }
      var body = document.createElement('div');
      body.className = 'section-body';
      // Only top-level sections start collapsed. Subsections are open once their parent is opened.
      if (level <= 2) {
        body.style.display = 'none';
      } else {
        block.classList.add('open');
      }
      var parent = open.length ? open[open.length - 1].body : root;
      parent.appendChild(block);
      parent.appendChild(body);
      block.classList.add('wh-heading');
      block.classList.add('wh-h' + level);
      block.addEventListener('click', function (e) {
        if (e.target && e.target.closest && e.target.closest('a')) return;
        var visible = body.style.display !== 'none';
        body.style.display = visible ? 'none' : 'block';
        block.classList.toggle('open', !visible);
      });
      open.push({ level: level, body: body });
    } else {
      var parent = open.length ? open[open.length - 1].body : root;
      parent.appendChild(node);
    }
  });

  document.querySelectorAll('.mw-parser-output table').forEach(function (table) {
    if (table.closest('.infobox, .infobox_v2, .infobox_v3, .portable-infobox')) return;
    if (table.parentElement && table.parentElement.closest('table')) return;
    if (table.parentElement && table.parentElement.classList.contains('table-wrap')) return;
    var wrap = document.createElement('div');
    wrap.className = 'table-wrap';
    table.parentNode.insertBefore(wrap, table);
    wrap.appendChild(table);
  });

  function markImageLoaded(img) {
    img.classList.add('wh-loaded');
  }
  document.querySelectorAll('img').forEach(function (img) {
    if (img.getAttribute('src') && img.getAttribute('src').indexOf('//') === 0) {
      img.setAttribute('src', 'https:' + img.getAttribute('src'));
    }
    if (img.complete) {
      markImageLoaded(img);
    } else {
      img.addEventListener('load', function () { markImageLoaded(img); }, { once: true });
      img.addEventListener('error', function () { markImageLoaded(img); }, { once: true });
    }
  });

  function pickVideoSource(v) {
    function usable(u) {
      return !!u && u.indexOf('blob:') !== 0 && !/\.(mpd|m3u8)(\?|$)/i.test(u);
    }
    var sources = Array.prototype.slice.call(v.querySelectorAll('source'));
    function score(s) {
      var type = s.type || '';
      var src = s.src || '';
      var supported = /video\/(webm|mp4)/i.test(type) || /\.(webm|mp4)(\?|$)/i.test(src);
      if (!supported) return 1e9;
      var w = parseInt(s.getAttribute('data-width') || '0', 10);
      return Math.abs(w - 720);
    }
    var candidates = sources.filter(function (s) { return usable(s.src) && score(s) < 1e9; });
    if (!candidates.length) {
      candidates = sources.filter(function (s) { return usable(s.src); });
    }
    candidates.sort(function (a, b) { return score(a) - score(b); });
    if (candidates.length) return candidates[0].src;
    var cur = v.currentSrc || v.src || '';
    return usable(cur) ? cur : '';
  }

  document.querySelectorAll('.mw-parser-output video').forEach(function (video) {
    video.setAttribute('controlsList', 'nofullscreen');
    if (video.parentElement && video.parentElement.classList.contains('video-shell')) return;
    var shell = document.createElement('div');
    shell.className = 'video-shell';
    video.parentNode.insertBefore(shell, video);
    shell.appendChild(video);
    var btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'video-fs-btn';
    btn.setAttribute('aria-label', 'Fullscreen');
    btn.innerHTML = '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="white" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="15 3 21 3 21 9"/><polyline points="9 21 3 21 3 15"/><line x1="21" y1="3" x2="14" y2="10"/><line x1="3" y1="21" x2="10" y2="14"/></svg>';
    btn.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      function fallback() {
        var url = pickVideoSource(video);
        if (url && window.WikiHubMedia) {
          var time = video.currentTime || 0;
          try { video.pause(); } catch (err) {}
          window.__wikihubLastVideo = video;
          window.WikiHubMedia.open(
            'video',
            url,
            video.getAttribute('data-mwtitle') || '',
            time,
            true
          );
        }
      }
      var started = false;
      try {
        if (video.requestFullscreen) {
          started = true;
          var p = video.requestFullscreen();
          if (p && p.catch) p.catch(fallback);
        } else if (video.webkitEnterFullscreen) {
          started = true;
          video.webkitEnterFullscreen();
        } else if (video.webkitRequestFullscreen) {
          started = true;
          video.webkitRequestFullscreen();
        }
      } catch (err) {}
      if (!started) fallback();
    });
    shell.appendChild(btn);
  });

  function fullUrl(src) {
    if (!src) return '';
    if (src.indexOf('//') === 0) src = 'https:' + src;
    var clean = src.split('?')[0];
    clean = clean.replace('//thumb.wikimedia.org/', '//upload.wikimedia.org/');
    var m = clean.match(/^(https?:\/\/[^\/]+)\/(.+)\/thumb\/(.+)\/[^\/]+$/);
    if (m) return m[1] + '/' + m[2] + '/' + m[3];
    return clean;
  }

  document.addEventListener('click', function (e) {
    var target = e.target;
    if (!target || !target.closest) return;
    var media = target.closest('[data-media-type]');
    if (media) {
      var murl = media.getAttribute('data-media-url') || '';
      if (murl && window.WikiHubMedia) {
        e.preventDefault();
        e.stopPropagation();
        window.WikiHubMedia.open(
          media.getAttribute('data-media-type') || 'image',
          murl,
          media.getAttribute('data-media-title') || '',
          0,
          false
        );
      }
      return;
    }
    var img = target.closest('img');
    if (img) {
      if (img.closest('.ws-header, .plainSister, .mwe-math-element')) return;
      var rect = img.getBoundingClientRect();
      if (rect.width >= 48 || rect.height >= 48 || img.getAttribute('data-full-url')) {
        var full = img.getAttribute('data-full-url') ||
          fullUrl(img.getAttribute('src') ? new URL(img.getAttribute('src'), document.baseURI).href : (img.currentSrc || ''));
        if (full && window.WikiHubMedia) {
          e.preventDefault();
          e.stopPropagation();
          window.WikiHubMedia.open('image', full, img.getAttribute('alt') || '', 0, false);
        }
      }
      return;
    }
  }, true);
})();
        """.trimIndent()
}
