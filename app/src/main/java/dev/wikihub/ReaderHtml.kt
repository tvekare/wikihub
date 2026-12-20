package dev.wikihub

object ReaderHtml {
    private val scriptTag = Regex("""(?is)<script[^>]*>.*?</script>""")
    private val onAttrDouble = Regex("""(?i)\son[a-z]+\s*=\s*"[^"]*"""")
    private val onAttrSingle = Regex("""(?i)\son[a-z]+\s*=\s*'[^']*'""")

    fun build(raw: String, dark: Boolean): String {
        val body =
            raw
                .replace("src=\"//", "src=\"https://")
                .replace("srcset=\"//", "srcset=\"https://")
                .replace("poster=\"//", "poster=\"https://")
                .replace(scriptTag, "")
                .replace(onAttrDouble, "")
                .replace(onAttrSingle, "")
        val bg = if (dark) "#101418" else "#ffffff"
        val fg = if (dark) "#e6e8eb" else "#202122"
        val muted = if (dark) "#9aa0a6" else "#54595d"
        val link = if (dark) "#8ab4f8" else "#3366cc"
        val border = if (dark) "#2a2f36" else "#eaecf0"
        val surface = if (dark) "#181c22" else "#f8f9fa"
        val scheme = if (dark) "dark" else "light"
        return """
<!DOCTYPE html>
<html><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
<style>
:root {
  color-scheme: $scheme;
  --bg: $bg; --fg: $fg; --muted: $muted; --link: $link; --border: $border; --surface: $surface;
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
a { color: var(--link); text-decoration: none; }
a:active { opacity: 0.55; }
p { margin: 0 0 0.95em; }
img { max-width: 100%; height: auto; }
figure, .thumb, .gallerybox { max-width: 100%; }
figure { margin: 1em 0; }
figcaption, .thumbcaption {
  font-size: 0.84em; line-height: 1.4; color: var(--muted); padding-top: 0.35em;
}
.mw-parser-output .tright, .mw-parser-output .tleft,
.mw-parser-output .thumb.tright, .mw-parser-output .thumb.tleft {
  float: none; margin: 1em 0; max-width: 100%;
}
.mw-parser-output .infobox, .mw-parser-output .infobox_v2,
.mw-parser-output .infobox_v3, .mw-parser-output .portable-infobox {
  float: none !important; width: auto !important; max-width: 100% !important;
  margin: 1em 0; font-size: 0.88em; background: var(--surface);
  border: 1px solid var(--border); border-radius: 8px; padding: 8px;
}
.mw-parser-output .infobox td, .mw-parser-output .infobox th { padding: 4px 6px; }
.mw-parser-output table { border-collapse: collapse; }
.mw-parser-output table.wikitable { font-size: 0.9em; }
.mw-parser-output table.wikitable th, .mw-parser-output table.wikitable td {
  border: 1px solid var(--border); padding: 6px 8px; text-align: left; vertical-align: top;
}
.mw-parser-output .table-wrap {
  overflow-x: auto; -webkit-overflow-scrolling: touch; max-width: 100%; margin: 1em 0;
}
.mw-parser-output .table-wrap table { margin: 0; }
.mw-parser-output .wh-heading {
  display: flex; align-items: center; cursor: pointer; user-select: none;
  margin: 1.5em 0 0.55em; padding-top: 0.55em; border-top: 1px solid var(--border);
  -webkit-tap-highlight-color: transparent;
}
.mw-parser-output .wh-heading h1, .mw-parser-output .wh-heading h2,
.mw-parser-output .wh-heading h3, .mw-parser-output .wh-heading h4,
.mw-parser-output .wh-heading h5, .mw-parser-output .wh-heading h6 {
  margin: 0; flex: 1; line-height: 1.3; font-weight: 600;
}
.mw-parser-output .wh-heading.wh-h2 h2, .mw-parser-output h2.wh-heading { font-size: 1.45em; }
.mw-parser-output .wh-heading.wh-h3 h3, .mw-parser-output h3.wh-heading { font-size: 1.22em; }
.mw-parser-output .wh-heading.wh-h4 h4, .mw-parser-output h4.wh-heading { font-size: 1.08em; }
.mw-parser-output .wh-heading::after {
  content: ""; display: block; flex: 0 0 auto; width: 8px; height: 8px;
  margin-left: 12px; border-right: 2px solid var(--muted); border-bottom: 2px solid var(--muted);
  transform: rotate(-45deg); transition: transform 0.15s ease;
}
.mw-parser-output .wh-heading.open::after { transform: rotate(45deg); }
.mw-parser-output .section-body { padding-bottom: 0.2em; }
.mw-parser-output .mw-editsection, #toc, .toc, .navbox, .vertical-navbox,
.mw-parser-output .sistersitebox, .mw-parser-output .side-box, .mw-parser-output .portalbox {
  display: none !important;
}
.mw-parser-output .mw-references-wrap { font-size: 0.86em; color: var(--muted); }
.mw-parser-output .mw-references-wrap a { color: var(--link); }
.mw-parser-output .reference { font-size: 0.78em; vertical-align: super; }
.mw-parser-output .gallery { display: flex; flex-wrap: wrap; gap: 8px; padding: 0; margin: 1em 0; }
.mw-parser-output .gallerybox { width: auto !important; }
.mw-parser-output .gallerybox .thumb { margin: 0; }
.mw-parser-output .hatnote, .mw-parser-output .dablink { font-style: italic; color: var(--muted); font-size: 0.9em; }
.mw-parser-output .mw-empty-elt { display: none; }
.mw-parser-output .thumbinner { width: auto !important; max-width: 100%; background: transparent !important; }
.mw-parser-output .thumbimage { max-width: 100%; height: auto; }
.mw-parser-output dl, .mw-parser-output dd { margin-left: 0; }
.mw-parser-output ul, .mw-parser-output ol { padding-left: 1.4em; }
.mw-parser-output .plainlist ul, .mw-parser-output .hlist ul { padding-left: 0; list-style: none; }
.mw-parser-output code, .mw-parser-output pre { font-family: monospace; font-size: 0.9em; }
.mw-parser-output pre { white-space: pre-wrap; overflow-x: auto; background: var(--surface); padding: 8px; border-radius: 6px; }
</style>
</head>
<body>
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
      var body = document.createElement('div');
      body.className = 'section-body';
      body.style.display = 'none';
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
    if (table.parentElement && table.parentElement.classList.contains('table-wrap')) return;
    var wrap = document.createElement('div');
    wrap.className = 'table-wrap';
    table.parentNode.insertBefore(wrap, table);
    wrap.appendChild(table);
  });

  document.querySelectorAll('img').forEach(function (img) {
    img.loading = 'lazy';
    if (img.getAttribute('src') && img.getAttribute('src').indexOf('//') === 0) {
      img.setAttribute('src', 'https:' + img.getAttribute('src'));
    }
  });
})();
        """.trimIndent()
}
