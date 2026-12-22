// Hyper: reconhecedor de tipo de pagina (etapa 1, so observa e avisa).
// Tipos: inicial/listagem, lista de episodios, player.
// Regras gerais: endereco + titulo + conteudo. Sem certeza, nao mostra nada.
(function () {
  if (window.__hyperPageType) return;
  window.__hyperPageType = true;

  function norm(s) {
    return (s || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  }

  function detect() {
    var url = norm(location.pathname + location.search);
    var title = norm(document.title);
    var h1 = norm((document.querySelector("h1") || {}).textContent || "");
    var bodyText = norm(document.body ? document.body.innerText.slice(0, 4000) : "");

    var hasPlayer = !!document.querySelector(
      "video, iframe[src*='embed'], iframe[src*='player'], iframe[src*='video']"
    );
    var epLinks = 0;
    var links = document.querySelectorAll("a[href]");
    for (var i = 0; i < links.length && i < 600; i++) {
      var href = norm(links[i].getAttribute("href") || "");
      if (/episodio[-_/]?\d|episode[-_/]?\d|\/ep[-_/]?\d/.test(href)) epLinks++;
    }
    var seasonBtns = /temporada\s*\d|season\s*\d/.test(bodyText);

    // Player: episodio/filme no endereco, ou player presente com titulo de episodio
    if (/episodio[-_/]?\d|episode[-_/]?\d|temporada[-_/]?\d.*episodio/.test(url)) return "player";
    if (/\bepisodio\s*\d+\b/.test(h1) && hasPlayer) return "player";
    if (/-(1080p|720p|480p|leg|dublado|legendado)(_|$|\/|\.)/.test(url) && hasPlayer) return "player";
    if (/\/assistir\/|\/watch\/|\/player\//.test(url)) return "player";

    // Lista de episodios: endereco indica, ou muitos links de episodio sem player
    if (/lista-de-episodios|lista_de_episodios|\/anime\/|\/serie\/|\/series\/|\/temporada/.test(url)) return "lista";
    if (epLinks >= 5 && !hasPlayer) return "lista";
    if (epLinks >= 8 && seasonBtns) return "lista";

    // Inicial/listagem/busca
    if (location.pathname === "/" || location.pathname === "") return "inicial";
    if (/search|busca|browse|categoria|genero|filmes|series|animes/.test(url)) return "inicial";
    if (epLinks === 0 && !hasPlayer) return "inicial";

    return "";
  }

  function show(kind) {
    if (!kind) return;
    var labels = {
      inicial: "Hyper: página inicial / listagem",
      lista: "Hyper: lista de episódios",
      player: "Hyper: página do player"
    };
    var old = document.getElementById("__hyper_pt");
    if (old) old.remove();
    var el = document.createElement("div");
    el.id = "__hyper_pt";
    el.textContent = labels[kind];
    el.style.cssText =
      "position:fixed;left:12px;bottom:84px;z-index:2147483647;" +
      "background:rgba(20,8,8,.92);color:#ffb3b3;border:1px solid rgba(255,80,80,.5);" +
      "border-radius:999px;padding:7px 13px;font:600 12px system-ui,sans-serif;" +
      "box-shadow:0 4px 14px rgba(0,0,0,.45);pointer-events:none";
    document.body.appendChild(el);
    setTimeout(function () { if (el.parentNode) el.remove(); }, 6000);
  }

  function run() {
    try { show(detect()); } catch (e) { }
  }
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () { setTimeout(run, 600); });
  } else {
    setTimeout(run, 600);
  }
})();
