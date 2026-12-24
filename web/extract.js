// Runs inside a page the reader has opened and chosen to save. Returns the readable part as JSON text.
(() => {
  const len = e => (e.innerText || '').trim().length;
  const picks = ['#faqwrap', '#faqtext', '.ffaq', '.faqtext', '#mw-content-text', '.entry-content', '.post-content', '.article-content', 'article', 'main', '[role=main]', '#content'];
  const all = picks.flatMap(q => [...document.querySelectorAll(q)]).filter(e => len(e) > 200);
  // The first pick that holds most of the readable text wins, so a wrapper with menus does not.
  const big = Math.max(0, ...all.map(len)), root = all.find(e => len(e) >= big * .6) || document.body;
  // The guide's own "next" link, if it stays on this site and in this guide's part of it.
  const next = (() => {
    const here = new URL(location.href), dir = here.pathname.split('/').slice(0, 3).join('/');
    const L = [...document.querySelectorAll('link[rel=next],a[rel=next],a[href]')].filter(a => a.rel === 'next' || /^\W*(next( (page|section|chapter|part))?|continue)\W*$/i.test((a.textContent || a.title || '').trim()) || /^next/i.test(a.getAttribute('aria-label') || ''));
    for (const a of L) { try { const u = new URL(a.getAttribute('href'), here); u.hash = ''; if (u.origin === here.origin && /^https?:$/.test(u.protocol) && u.pathname.startsWith(dir) && u.href !== here.href.replace(/#.*/, '')) return u.href; } catch {} }
    return '';
  })();
  const out = { title: document.title.trim(), url: location.href, next, imgs: [] };
  if (/^image\//.test(document.contentType || '')) return JSON.stringify({ ...out, type: 'file' });
  const pres = [...root.querySelectorAll('pre')].filter(p => !p.parentElement.closest('pre')), preLen = pres.reduce((a, p) => a + p.textContent.length, 0);
  if (preLen > 400 && preLen > len(root) * .6) return JSON.stringify({ ...out, type: 'text', body: pres.map(p => p.textContent).join('\n\n') });
  const o = [root, ...root.querySelectorAll('*')], copy = root.cloneNode(true), c = [copy, ...copy.querySelectorAll('*')], drop = [];
  const JUNK = /^(SCRIPT|STYLE|NOSCRIPT|IFRAME|NAV|FORM|BUTTON|INPUT|SELECT|TEXTAREA|SVG|VIDEO|AUDIO|CANVAS|OBJECT|EMBED|FOOTER|ASIDE|LINK|META|TEMPLATE)$/i;
  const NOISE = /(^|[\s_-])(ads?|advert\w*|sidebar|comments?|share|social|cookie\w*|newsletter|breadcrumbs?|editsection|navbox|related)([\s_-]|$)/i;
  o.forEach((e, i) => {
    const k = c[i]; if (i && (JUNK.test(e.tagName) || NOISE.test((e.getAttribute('class') || '') + ' ' + e.id) || getComputedStyle(e).display === 'none')) { drop.push(k); return; }
    let keep = {};
    if (e.tagName === 'IMG') {
      const lazy = e.getAttribute('data-src') || e.getAttribute('data-lazy-src') || e.getAttribute('data-original'), u = lazy || e.currentSrc || e.src, w = e.naturalWidth || +e.getAttribute('width') || 0;
      let abs = ''; try { abs = new URL(u, location.href).href; } catch {}
      if (!/^https?:/.test(abs) || w && w < 48) { drop.push(k); return; }
      let n = out.imgs.indexOf(abs); if (n < 0) n = out.imgs.push(abs) - 1;
      keep = { src: 'faq-img:' + n, alt: e.alt || '' };
    }
    [...k.attributes].forEach(a => k.removeAttribute(a.name)); for (const a in keep) k.setAttribute(a, keep[a]);
  });
  drop.forEach(k => k.remove());
  return JSON.stringify({ ...out, type: 'html', body: copy.innerHTML });
})()
