// Hyper: sobrescrita visual etapa 2.
// Inicial/listagem: grade de capas do proprio site no visual do Hyper.
// Lista de episodios: episodios organizados em grade limpa.
// Player: nao mexe. Botao fechar volta ao site original.
(function () {
  if (document.getElementById("__hyper_overlay") ||
      document.getElementById("__hyper_player_theme")) return;

  function norm(s) {
    return (s || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  }
  function clean(s) { return (s || "").replace(/\s+/g, " ").trim(); }

  // Sistema de pontos: varios sinais juntos decidem se e site de
  // filme/serie/anime. Um sinal sozinho pode enganar.
  function mediaScore() {
    var url = norm(location.pathname + location.search);
    var title = norm(document.title);
    var text = norm(document.body ? document.body.innerText.slice(0, 5000) : "");
    var score = 0;
    if (/anime|serie|filme|episodio|assistir|dorama|novela|desenho/.test(url)) score += 2;
    if (/anime|serie|filme|episodio|dublado|legendado/.test(title)) score += 1;
    if (document.querySelector("video, iframe[src*='embed'], iframe[src*='player']")) score += 2;
    var words = ["dublado", "legendado", "temporada", "sinopse", "episodio", "assistir online"];
    for (var i = 0; i < words.length; i++) if (text.indexOf(words[i]) >= 0) score += 1;
    if (episodeLinks().length >= 5) score += 2;
    return score;
  }

  function detect() {
    var url = norm(location.pathname + location.search);
    var h1 = norm((document.querySelector("h1") || {}).textContent || "");
    var hasPlayer = !!document.querySelector(
      "video, iframe[src*='embed'], iframe[src*='player'], iframe[src*='video']"
    );
    var epLinks = episodeLinks().length;
    var kind = "";
    if (/episodio[-_/]?\d|episode[-_/]?\d|temporada[-_/]?\d.*episodio/.test(url)) kind = "player";
    else if (/\bepisodio\s*\d+\b/.test(h1) && hasPlayer) kind = "player";
    else if (/-(1080p|720p|480p|leg|dublado|legendado)(_|$|\/|\.)/.test(url)) kind = "player";
    else if (/\/assistir\/|\/watch\/|\/player\//.test(url)) kind = "player";
    else if (/lista-de-episodios|lista_de_episodios|\/anime\/|\/animes\/|\/serie\/|\/series\/|\/dorama\/|\/doramas\/|\/novela\/|\/desenho\//.test(url)) kind = "lista";
    else if (location.pathname === "/" || location.pathname === "") kind = "inicial";
    else if (epLinks >= 5 && !hasPlayer) kind = "lista";
    else if (/search|busca|browse|categoria|genero|filme|filmes|serie|series|anime|animes|dorama|doramas|novela|novelas|desenho|desenhos|lancamentos|populares/.test(url)) kind = "inicial";
    if (!kind) return "";
    // Pontos so barram pagina sem nenhum sinal de midia depois de
    // carregada; nunca atrasam a sobrescrita.
    if (document.readyState === "complete" && mediaScore() < 2 &&
        !/episodio|assistir|lista-de-episodios|anime|serie|filme/.test(url)) return "";
    return kind;
  }

  function imgSrc(img) {
    if (!img) return "";
    return img.getAttribute("data-src") || img.getAttribute("data-lazy-src") ||
      img.currentSrc || img.src || "";
  }

  function cards() {
    var out = [], seen = {};
    var links = document.querySelectorAll("a[href]");
    for (var i = 0; i < links.length; i++) {
      var a = links[i];
      var href = a.href || "";
      if (!href || href.indexOf("javascript:") === 0) continue;
      var img = a.querySelector("img");
      var src = imgSrc(img);
      if (!src || /logo|banner|icon|avatar|sprite/i.test(src)) continue;
      var name = clean(a.getAttribute("title") || (img && img.alt) || a.textContent);
      if (!name || name.length < 2) continue;
      var key = href.split("#")[0];
      if (seen[key]) continue;
      seen[key] = true;
      out.push({ name: name, href: href, img: src });
    }
    return out;
  }

  function episodeLinks() {
    var out = [], seen = {};
    var links = document.querySelectorAll("a[href]");
    for (var i = 0; i < links.length; i++) {
      var a = links[i];
      var href = norm(a.getAttribute("href") || "");
      if (!/episodio[-_/]?\d|episode[-_/]?\d|\/ep[-_/]?\d/.test(href)) continue;
      var full = a.href;
      if (seen[full]) continue;
      seen[full] = true;
      var name = clean(a.getAttribute("title") || a.textContent);
      var m = href.match(/episodio[-_/]?(\d+)|episode[-_/]?(\d+)|\/ep[-_/]?(\d+)/);
      var num = m ? (m[1] || m[2] || m[3]) : "";
      var sm = href.match(/(\d+)a?-temporada|temporada[-_/]?(\d+)|season[-_/]?(\d+)/);
      var season = sm ? (sm[1] || sm[2] || sm[3]) : "";
      if (!name || /^assistir$/i.test(name) || name.length < 3) {
        name = num ? "Episódio " + num : "Episódio";
      }
      out.push({ name: name, href: full, img: "", num: num, season: season });
    }
    return out;
  }

  function esc(s) {
    return String(s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }

  function navLinks() {
    var out = [], seen = {};
    var words = /^(inicio|início|home|filmes?|s[eé]ries?|animes?|doramas?|novelas?|desenhos?|categorias?|g[eê]neros?|lan[cç]amentos?|mais acessados|novos v[ií]deos|canais ao vivo|mapa)/i;
    var links = document.querySelectorAll("nav a[href], header a[href], aside a[href], [class*='menu'] a[href], [class*='categor'] a[href]");
    for (var i = 0; i < links.length; i++) {
      var name = clean(links[i].textContent);
      var href = links[i].href || "";
      if (!name || name.length > 28 || !words.test(name)) continue;
      if (seen[href]) continue;
      seen[href] = true;
      out.push({ name: name, href: href });
      if (out.length >= 14) break;
    }
    return out;
  }

  function siteName() {
    var host = location.hostname.replace(/^www\./, "");
    var base = host.split(".")[0];
    return base.charAt(0).toUpperCase() + base.slice(1);
  }

  function build(kind, items) {
    if (!items.length) return;
    var title = kind === "inicial"
      ? siteName()
      : clean((document.querySelector("h1") || {}).textContent || document.title);
    var nav = kind === "inicial" ? navLinks() : [];
    var searchForm = document.querySelector(
      "form[action*='search'], form[action*='busca'], form[role='search']");
    var searchInput = searchForm
      ? searchForm.querySelector("input[type='search'], input[type='text'], input:not([type])")
      : document.querySelector("input[type='search']");
    var searchAction = searchForm ? searchForm.action : "";
    var searchParam = searchInput && searchInput.name ? searchInput.name : "keywords";
    var searchHtml = kind === "inicial"
      ? '<div class="search"><input id="__hyper_q" type="search" placeholder="Pesquisar no site…" enterkeyhint="search">' +
        '<button id="__hyper_go" aria-label="Pesquisar">⌕</button></div>'
      : "";
    var navHtml = nav.length
      ? '<div class="nav">' + nav.map(function (n) {
          return '<a class="chip" href="' + esc(n.href) + '">' + esc(n.name) + "</a>";
        }).join("") + "</div>"
      : "";
    var root = document.createElement("div");
    root.id = "__hyper_overlay";
    var cardsHtml;
    if (kind === "lista") {
      cardsHtml = '<div class="list">' + items.map(function (it, idx) {
        var label = it.season
          ? "T" + it.season + " · " + it.name
          : it.name;
        return '<a class="row" href="' + esc(it.href) + '">' +
          '<span class="play">▶</span><span class="rnm">' + esc(label) + "</span></a>";
      }).join("") + "</div>";
    } else {
    cardsHtml = items.map(function (it) {
      var pic = it.img
        ? '<img loading="lazy" src="' + esc(it.img) + '" alt="">'
        : '<div class="ph">▶</div>';
      return '<a class="card" href="' + esc(it.href) + '">' + pic +
        '<span class="nm">' + esc(it.name) + "</span></a>";
    }).join("");
    }
    root.innerHTML =
      "<style>" +
      "#__hyper_overlay{position:fixed;inset:0;z-index:2147483646;overflow-y:auto;" +
      "background:#0d0505;color:#f5e9e9;font-family:system-ui,sans-serif;padding:18px 14px 90px}" +
      "#__hyper_overlay .top{display:flex;align-items:center;gap:10px;margin-bottom:14px}" +
      "#__hyper_overlay .ttl{flex:1;font-size:34px;font-weight:800;line-height:1.1;letter-spacing:-.02em}" +
      "#__hyper_overlay .nav{display:flex;gap:8px;overflow-x:auto;padding-bottom:12px;margin-bottom:4px;scrollbar-width:none}" +
      "#__hyper_overlay .search{display:flex;gap:8px;margin-bottom:12px}" +
      "#__hyper_overlay .search input{flex:1;background:#1c0d0d;color:#f5e9e9;border:1px solid rgba(255,120,120,.3);" +
      "border-radius:999px;padding:11px 16px;font-size:15px;outline:none}" +
      "#__hyper_overlay .search button{flex:none;width:46px;border-radius:50%;background:#3a1414;color:#ff8a8a;" +
      "border:1px solid rgba(255,120,120,.4);font-size:20px;font-weight:700}" +
      "#__hyper_overlay .chip{flex:none;background:#2a1212;color:#ffb3b3;border:1px solid rgba(255,120,120,.3);" +
      "border-radius:999px;padding:8px 14px;font-size:13.5px;font-weight:600;text-decoration:none}" +
      "#__hyper_overlay .close{background:#2a1212;color:#ffb3b3;border:1px solid rgba(255,80,80,.45);" +
      "border-radius:999px;padding:8px 14px;font-size:13px;font-weight:600}" +
      "#__hyper_overlay .grid{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}" +
      "#__hyper_overlay .card{display:flex;flex-direction:column;gap:7px;text-decoration:none;color:#f5e9e9;" +
      "background:#1c0d0d;border:1px solid rgba(255,120,120,.16);border-radius:16px;padding:8px}" +
      "#__hyper_overlay .card:active{transform:scale(.97)}" +
      "#__hyper_overlay .card img{width:100%;aspect-ratio:2/3;object-fit:cover;border-radius:11px;display:block;background:#2a1212}" +
      "#__hyper_overlay .ph{width:100%;aspect-ratio:2/3;border-radius:11px;background:#2a1212;" +
      "display:flex;align-items:center;justify-content:center;font-size:26px;color:#ff6b6b}" +
      "#__hyper_overlay .list{display:flex;flex-direction:column;gap:8px}" +
      "#__hyper_overlay .row{display:flex;align-items:center;gap:12px;text-decoration:none;color:#f5e9e9;" +
      "background:#1c0d0d;border:1px solid rgba(255,120,120,.16);border-radius:14px;padding:13px 14px}" +
      "#__hyper_overlay .row:active{transform:scale(.99)}" +
      "#__hyper_overlay .play{width:34px;height:34px;flex:none;border-radius:50%;background:#3a1414;" +
      "color:#ff6b6b;display:flex;align-items:center;justify-content:center;font-size:13px}" +
      "#__hyper_overlay .rnm{font-size:15px;font-weight:600;line-height:1.3}" +
      "#__hyper_overlay .nm{font-size:12.5px;font-weight:600;line-height:1.3;" +
      "display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}" +
      "</style>" +
      '<div class="top"><div class="ttl">' + esc(title) + "</div>" +
      '<button class="close" id="__hyper_close">Ver site original</button></div>' + searchHtml + navHtml +
      (kind === "lista" ? cardsHtml : '<div class="grid">' + cardsHtml + "</div>");
    document.body.appendChild(root);
    document.getElementById("__hyper_close").onclick = function () { root.remove(); showSite(); };
    var goBtn = document.getElementById("__hyper_go");
    if (goBtn) {
      var doSearch = function () {
        var q = document.getElementById("__hyper_q").value.trim();
        if (!q) return;
        var base = searchAction || (location.origin + "/search.php");
        location.href = base + (base.indexOf("?") >= 0 ? "&" : "?") +
          searchParam + "=" + encodeURIComponent(q);
      };
      goBtn.onclick = doSearch;
      document.getElementById("__hyper_q").addEventListener("keydown", function (e) {
        if (e.key === "Enter") doSearch();
      });
    }
  }

  function themePlayer() {
    showSite();
    if (document.getElementById("__hyper_player_theme")) return;
    var title = clean((document.querySelector("h1") || {}).textContent || document.title);
    var bar = document.createElement("div");
    bar.id = "__hyper_player_theme";
    bar.innerHTML =
      "<style>" +
      "body{background:#0d0505!important}" +
      "#__hyper_player_theme{position:sticky;top:0;z-index:2147483645;display:flex;align-items:center;gap:10px;" +
      "background:rgba(20,8,8,.97);color:#f5e9e9;font-family:system-ui,sans-serif;padding:12px 14px;" +
      "border-bottom:1px solid rgba(255,120,120,.25)}" +
      "#__hyper_player_theme .pt{flex:1;font-size:16px;font-weight:700;line-height:1.3}" +
      "#__hyper_player_theme .orig{background:#2a1212;color:#ffb3b3;border:1px solid rgba(255,80,80,.45);" +
      "border-radius:999px;padding:7px 12px;font-size:12px;font-weight:600;flex:none}" +
      "</style>" +
      '<div class="pt">' + esc(title) + "</div>" +
      '<button class="orig" id="__hyper_player_orig">Site original</button>';
    document.body.insertBefore(bar, document.body.firstChild);
    document.getElementById("__hyper_player_orig").onclick = function () {
      showSite();
      bar.remove();
      var syn = document.getElementById("__hyper_synopsis");
      if (syn) syn.remove();
    };
    // Limpeza: esconde o que suja a tela, menos player e download.
    var junk = /telegram|assinar vip|alugue a api|xtream|entre agora|grupo do/i;
    var els = document.querySelectorAll("header, nav, footer, [class*='banner'], [class*='popup'], [id*='banner']");
    for (var j = 0; j < els.length; j++) els[j].style.display = "none";
    var all = document.querySelectorAll("div, section, aside, a, button");
    for (var k = 0; k < all.length; k++) {
      var el = all[k];
      if (el.id === "__hyper_player_theme" || el.id === "__hyper_synopsis") continue;
      if (el.querySelector("video, iframe")) continue;
      var t = clean(el.textContent);
      if (t.length < 120 && junk.test(t) && !/download/i.test(t)) {
        el.style.display = "none";
      }
    }
    // Sinopse: paragrafo mais longo da pagina, exibido no tema do Hyper.
    var best = "";
    var ps = document.querySelectorAll("p");
    for (var i = 0; i < ps.length; i++) {
      var t = clean(ps[i].textContent);
      if (t.length > best.length && t.length >= 80 &&
          !/telegram|vip|alugue|api xtream|copyright/i.test(t)) best = t;
    }
    if (best) {
      var syn = document.createElement("div");
      syn.id = "__hyper_synopsis";
      syn.innerHTML =
        "<style>#__hyper_synopsis{background:#1c0d0d;color:#e8d5d5;font-family:system-ui,sans-serif;" +
        "border:1px solid rgba(255,120,120,.18);border-radius:16px;padding:14px;margin:12px;" +
        "font-size:14.5px;line-height:1.55}" +
        "#__hyper_synopsis .st{color:#ffb3b3;font-weight:700;font-size:13px;margin-bottom:6px;" +
        "text-transform:uppercase;letter-spacing:.06em}</style>" +
        '<div class="st">Sinopse</div>' + esc(best);
      bar.after(syn);
    }
  }

  function run() {
    try {
      var kind = detect();
      if (kind === "inicial" && mediaScore() < 3) return;
      if (kind === "inicial") build(kind, cards());
      else if (kind === "lista") build(kind, episodeLinks());
      else if (kind === "player") themePlayer();
    } catch (e) { }
  }
  function hideSite() {
    if (document.getElementById("__hyper_hide")) return;
    var st = document.createElement("style");
    st.id = "__hyper_hide";
    st.textContent =
      "body>*:not(#__hyper_overlay):not(#__hyper_player_theme):not(#__hyper_synopsis)" +
      "{visibility:hidden!important}" +
      "#__hyper_overlay,#__hyper_player_theme,#__hyper_synopsis{visibility:visible!important}";
    (document.head || document.documentElement).appendChild(st);
  }
  function showSite() {
    var st = document.getElementById("__hyper_hide");
    if (st) st.remove();
  }

  function skeleton() {
    hideSite();
    var kind = detect();
    if (kind !== "inicial" && kind !== "lista") return;
    if (document.getElementById("__hyper_overlay")) return;
    if (!document.body) return;
    var root = document.createElement("div");
    root.id = "__hyper_overlay";
    root.innerHTML =
      "<style>#__hyper_overlay{position:fixed;inset:0;z-index:2147483646;" +
      "background:#0d0505;color:#ffb3b3;font-family:system-ui,sans-serif;" +
      "display:flex;align-items:center;justify-content:center;font-size:16px;font-weight:600}</style>" +
      "Hyper carregando…";
    document.body.appendChild(root);
  }
  var tries = 0;
  function attempt() {
    var k = detect();
    var mediaHint = /anime|serie|filme|episodio|assistir|dorama|novela|desenho/.test(
      norm(location.pathname + " " + document.title));
    if ((k === "lista") || (k === "inicial" && mediaHint)) hideSite();
    else showSite();
    skeleton();
    var existing = document.getElementById("__hyper_overlay");
    if (existing && existing.querySelector(".grid, .list")) return;
    if (existing) existing.remove();
    run();
    var after = document.getElementById("__hyper_overlay");
    var themed = document.getElementById("__hyper_player_theme");
    if (themed) return;
    if ((!after || !after.querySelector(".grid, .list")) && tries++ < 30) {
      if (!after) skeleton();
      setTimeout(attempt, 200);
    } else if (!themed && (!after || !after.querySelector(".grid, .list"))) {
      // Nao montou: devolve o site, nunca deixa tela em branco.
      if (after) after.remove();
      showSite();
    }
  }
  attempt();
  document.addEventListener("DOMContentLoaded", attempt);
})();
