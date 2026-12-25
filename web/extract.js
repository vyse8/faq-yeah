// Runs inside a page the reader has opened and chosen to save. Returns the readable part as JSON text.
(() => {
  const len = e => (e.innerText || '').trim().length;
  const picks = ['#faqwrap', '#faqtext', '.ffaq', '.faqtext', '#mw-content-text', '.entry-content', '.post-content', '.article-content', 'article', 'main', '[role=main]', '#content'];
  const all = picks.flatMap(q => [...document.querySelectorAll(q)]).filter(e => len(e) > 200);
  // The first pick that holds most of the readable text wins, so a wrapper with menus does not.
  const big = Math.max(0, ...all.map(len)), root = all.find(e => len(e) >= big * .6) || document.body;
  const here = new URL(location.href); here.hash = '';
  // Sites sometimes check that a person is there first. That page is not a guide, and only the person can answer it.
  if (/^(just a moment|attention required|one moment|verify(ing)? you are|are you a robot)/i.test(document.title.trim()) || len(document.body) < 900 && document.querySelector('#challenge-form,#challenge-running,.cf-turnstile,.g-recaptcha,.h-captcha')) return JSON.stringify({ title: document.title.trim(), url: location.href, next: '', imgs: [], type: 'check' });
  const gf = /(^|\.)gamefaqs\.gamespot\.com$/.test(here.hostname);
  if (gf && /\/faqs\/?$/.test(here.pathname)) return JSON.stringify({ title: document.title.trim(), url: location.href, next: '', imgs: [], type: 'list' });

  /* Which links belong to this same guide? */
  const path = u => u.pathname.replace(/\/+$/, ''), own = path(here), dir = ((gf && own.match(/^\/[^/]+\/\d+-[^/]*\/faqs\/\d+/)) || [own.split('/').slice(0, 3).join('/')])[0];
  const link = a => { try { const u = new URL(a.getAttribute('href'), here); u.hash = ''; return u.origin === here.origin && /^https?:$/.test(u.protocol) ? u : null; } catch { return null; } };
  const same = u => path(u) + u.search === own + here.search, within = u => path(u) === dir || path(u).startsWith(dir + '/');
  const close = u => { const p = path(u); let n = 0; while (n < p.length && p[n] === own[n]) n++; return within(u) || p === own || n >= 10 && n >= own.lastIndexOf('/') + 3; };
  const links = [...document.querySelectorAll('a[href]')].map(a => ({ a, u: link(a), t: (a.textContent || '').replace(/\s+/g, ' ').trim() })).filter(x => x.u);
  // A list of this guide's own pages. The app makes its own contents, so these are left out of what is saved.
  const lists = [...document.querySelectorAll('ul,ol,nav,table,dl')].map(e => { const seen = new Set(), L = links.filter(x => e.contains(x.a) && within(x.u) && !/[?&](action|oldid|redlink|diff)=/.test(x.u.search) && !seen.has(path(x.u)) && seen.add(path(x.u))); return { e, L, chars: L.reduce((n, x) => n + x.t.length, 0) }; }).filter(x => x.L.length >= 3 && x.chars > len(x.e) * .6);
  const next = (() => {
    for (const l of document.querySelectorAll('link[rel=next],a[rel=next]')) { const u = link(l); if (u && close(u) && !same(u)) return u.href; }
    const said = links.filter(x => !same(x.u) && close(x.u));
    // "Next", "Next page", "Next: The Castle", but not "Next guide"
    const word = said.find(x => /^\W*(next|continue)\b/i.test(x.t || x.a.title || x.a.getAttribute('aria-label') || '') && x.t.length < 70 && !/^\W*next (game|guide|faq|post|article|topic|thread|review|video)\b/i.test(x.t)); if (word) return word.u.href;
    // Wikis often write "The Village | The Castle >", with the arrow in or right after the link
    const arrow = said.filter(x => within(x.u)).find(x => { const after = x.a.nextSibling && x.a.nextSibling.nodeType === 3 ? x.a.nextSibling.data : ''; return /[\u2192\u00bb\u203a\u25ba\u25b6>]\s*$/.test(x.t) || /^\s*[\u2192\u00bb\u203a\u25ba\u25b6>]/.test(after); }); if (arrow) return arrow.u.href;
    // Otherwise the page after this one in the guide's own contents
    const c = lists.sort((a, b) => b.L.length - a.L.length)[0]; if (!c) return '';
    const i = c.L.findIndex(x => same(x.u)), n = i >= 0 ? c.L[i + 1] : own === dir ? c.L[0] : null; return n ? n.u.href : '';
  })();
  const out = { title: document.title.trim(), url: location.href, next, imgs: [] };
  if (/^image\//.test(document.contentType || '')) return JSON.stringify({ ...out, type: 'file' });
  const pres = [...root.querySelectorAll('pre')].filter(p => !p.parentElement.closest('pre')), preLen = pres.reduce((a, p) => a + p.textContent.length, 0);
  if (preLen > 400 && preLen > len(root) * .6) return JSON.stringify({ ...out, type: 'text', body: pres.map(p => p.textContent).join('\n\n') });
  const o = [root, ...root.querySelectorAll('*')], copy = root.cloneNode(true), c = [copy, ...copy.querySelectorAll('*')], drop = [];
  const JUNK = /^(SCRIPT|STYLE|NOSCRIPT|IFRAME|NAV|FORM|BUTTON|INPUT|SELECT|TEXTAREA|SVG|VIDEO|AUDIO|CANVAS|OBJECT|EMBED|FOOTER|ASIDE|LINK|META|TEMPLATE)$/i;
  const NOISE = /(^|[\s_-])(ads?|advert\w*|sidebar|comments?|share|social|cookie\w*|newsletter|breadcrumbs?|editsection|navbox|ambox|messagebox|noprint|toc|related)([\s_-]|$)/i;
  o.forEach((e, i) => {
    const k = c[i]; if (i && (lists.some(x => x.e === e) || JUNK.test(e.tagName) || NOISE.test((e.getAttribute('class') || '') + ' ' + e.id) || getComputedStyle(e).display === 'none')) { drop.push(k); return; }
    let keep = {};
    if (e.tagName === 'IMG') {
      const lazy = e.getAttribute('data-src') || e.getAttribute('data-lazy-src') || e.getAttribute('data-original'), u = lazy || e.currentSrc || e.src, w = e.naturalWidth || +e.getAttribute('width') || 0;
      let abs = ''; try { abs = new URL(u, location.href).href; } catch {}
      if (!/^https?:/.test(abs) || w && w < 48) { drop.push(k); return; }
      let n = out.imgs.indexOf(abs); if (n < 0) n = out.imgs.push(abs) - 1;
      let file = ''; try { file = decodeURIComponent(abs.split(/[?#]/)[0].split('/').pop().replace(/%(?![0-9a-f]{2})/gi, '')).replace(/^\d+px-/, '').replace(/\.\w+$/, '').replace(/[_+-]+/g, ' '); } catch {}      // often the only sign that a picture is a map
      keep = { src: 'faq-img:' + n, alt: e.alt || '', title: file, ...(w ? { width: w } : {}) };
    }
    // Old guides write headings as bold text, often with a style that would be lost here.
    if (i && !/^(B|STRONG|H\d|TH)$/.test(e.tagName) && e.childElementCount < 4 && len(e) < 80 && +getComputedStyle(e).fontWeight >= 600 && +getComputedStyle(e.parentElement).fontWeight < 600) keep['data-b'] = '1';
    [...k.attributes].forEach(a => k.removeAttribute(a.name)); for (const a in keep) k.setAttribute(a, keep[a]);
  });
  drop.forEach(k => k.remove());
  return JSON.stringify({ ...out, type: 'html', body: copy.innerHTML });
})()
