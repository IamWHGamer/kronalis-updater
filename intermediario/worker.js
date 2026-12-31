// Intermediario do Kronalis Updater (Cloudflare Worker).
// A chave do GitHub fica no segredo GITHUB_TOKEN da Cloudflare. NUNCA escreva a chave aqui.

const DONO = 'IamWHGamer';

const JANELA = {
  titulo: 'Mods do Kronalis',
  subtitulo: 'Antes de jogar, escolha o que quer baixar. Tudo opcional.',
  cor: '#b9a8ff',
  canto: 'Minecraft 1.21.4 · Fabric',
  logo: '',
};

// repo = repositorio; id = id do mod (fabric.mod.json); mostrar = aparece na telinha;
// filtro = trecho do nome do jar, quando a release tem mais de um.
// Quem tiver o endereco deste Worker consegue baixar os jars listados aqui.
const MODS = [
  { repo: 'kronalis-tela', id: 'kronalistela', nome: 'Kronalis Tela', categoria: 'Interface',
    descricao: 'Tela de início e HUD do Kronalis, leve e personalizável.', mostrar: true },
  { repo: 'kronalis-cpm-menu', id: 'kronalis_cpm_menu', nome: 'Kronalis CPM Menu', categoria: 'Personagem & Animações',
    descricao: 'Menus do CPM com as roupas, animações e opções dos personagens do Kronalis.', mostrar: true },
  { repo: 'kronalis-lighttex', id: 'kronalis_lighttex', nome: 'Kronalis LightTex', categoria: 'Desempenho',
    descricao: 'Faz as texturas usarem menos memória.', mostrar: true },
  { repo: 'kronalis-watermedia-compat', id: 'kronalis_watermedia', nome: 'Kronalis WaterMedia', categoria: 'Vídeo & Áudio',
    descricao: 'Telas de vídeo controladas pelo servidor. Instala o WaterMedia junto.', mostrar: true,
    filtro: 'watermedia-compat',
    // jars anexados na mesma release; 'jar' e o comeco do nome do arquivo
    dependencias: [
      { id: 'watermedia', nome: 'WaterMedia', jar: 'watermedia-', categoria: 'Motor de mídia',
        descricao: 'Necessário para o Kronalis WaterMedia.' },
      { id: 'watermedia_binaries', nome: 'WaterMedia Binaries', jar: 'watermedia_binaries-', categoria: 'Arquivos nativos',
        descricao: 'Necessário para o WaterMedia tocar vídeo e áudio.' },
    ] },
  { repo: 'kronalis-nexo-creative', id: 'kronalis_nexo_creative', nome: 'Kronalis Nexo Creative', categoria: 'Criativo',
    descricao: 'Itens do Nexo no inventário criativo.', mostrar: false },
  // Kronalis Armas leva modelos e sons do TACZ.
  { repo: 'kronalis-armas', id: 'kronalis_armas', nome: 'Kronalis Armas', categoria: 'Armas',
    descricao: 'Armas 3D com mira, recarga e silenciador.', mostrar: true, filtro: '-mod' },
];
// Pacote de textura: o zip anexado na ultima release desse repositorio.
const TEXTURA = { repo: 'kronalis-textura', nome: 'Textura do Kronalis', descricao: 'Pacote de textura do servidor.', mostrar: true };
// Para marcar um mod como obrigatorio (so muda a etiqueta): obrigatorio: true

// Modpacks: mods de outras pessoas (ou portados). Um repositorio PRIVADO com uma release para cada pacote;
// os jars vao anexados nela. A tag da release e o "tag" abaixo.
const PACOTES = {
  repo: 'kronalis-modpacks',
  lista: [
    { tag: 'obrigatorios', nome: 'Obrigatórios', descricao: 'O necessário para entrar no servidor.', obrigatorio: true },
    { tag: 'opcionais', nome: 'Opcionais', descricao: 'Para a experiência completa.' },
    { tag: 'gravacao', nome: 'Gravação', descricao: 'Para gravar com o Flashback.' },
  ],
};

const API = 'https://api.github.com';
const guardado = new Map(); // ultima release de cada repo, por 1 minuto

function cabecalhos(env, aceita) {
  return {
    Authorization: `Bearer ${env.GITHUB_TOKEN}`,
    Accept: aceita,
    'User-Agent': 'kronalis-updater',
    'X-GitHub-Api-Version': '2022-11-28',
  };
}

async function ultimaRelease(env, repo) {
  const g = guardado.get(repo);
  if (g && Date.now() - g.quando < 60000) return g.release;
  const r = await fetch(`${API}/repos/${DONO}/${repo}/releases/latest`, { headers: cabecalhos(env, 'application/vnd.github+json') });
  if (r.status === 404) throw new Error('sem release publicada (ou a chave nao tem acesso a este repositorio)');
  if (r.status === 401) throw new Error('chave invalida ou vencida');
  if (!r.ok) throw new Error(`o GitHub respondeu ${r.status}`);
  const release = await r.json();
  guardado.set(repo, { quando: Date.now(), release });
  return release;
}

async function releaseDoPacote(env, tag) {
  const chave = `${PACOTES.repo}@${tag}`;
  const g = guardado.get(chave);
  if (g && Date.now() - g.quando < 60000) return g.release;
  const r = await fetch(`${API}/repos/${DONO}/${PACOTES.repo}/releases/tags/${tag}`, { headers: cabecalhos(env, 'application/vnd.github+json') });
  if (r.status === 404) throw new Error('release nao encontrada (ou a chave nao tem acesso a este repositorio)');
  if (!r.ok) throw new Error(`o GitHub respondeu ${r.status}`);
  const release = await r.json();
  guardado.set(chave, { quando: Date.now(), release });
  return release;
}

const jarsDe = release => release.assets.filter(a => /^[A-Za-z0-9._+-]+\.jar$/.test(a.name));

async function montarPacotes(env, origem, situacao) {
  const pacotes = await Promise.all(PACOTES.lista.map(async p => {
    try {
      const jars = jarsDe(await releaseDoPacote(env, p.tag));
      situacao.push(`${PACOTES.repo} (${p.tag}): ok, ${jars.length} jar(s)`);
      return {
        id: p.tag, nome: p.nome, descricao: p.descricao, obrigatorio: !!p.obrigatorio,
        mods: jars.sort((a, b) => a.name.localeCompare(b.name)).map(a => ({
          id: a.name, nome: a.name.replace(/\.jar$/, ''), tamanho: a.size,
          arquivo: endereco(origem, PACOTES, a), sha256: sha(a),
        })),
      };
    } catch (e) {
      situacao.push(`${PACOTES.repo} (${p.tag}): ${e.message}`);
      return null;
    }
  }));
  return pacotes.filter(p => p && p.mods.length);
}

function escolherJar(release, mod) {
  const jar = release.assets.find(a => /^[A-Za-z0-9._+-]+\.jar$/.test(a.name)
    && !/-(sources|dev)\.jar$/.test(a.name) && (!mod.filtro || a.name.includes(mod.filtro)));
  if (!jar) throw new Error('a release nao tem um jar anexado');
  return jar;
}

function jarDaDependencia(release, dep) {
  return release.assets.find(a => /^[A-Za-z0-9._+-]+\.jar$/.test(a.name) && a.name.startsWith(dep.jar));
}

function escolherZip(release) {
  const zip = release.assets.find(a => /^[A-Za-z0-9._+-]+\.zip$/.test(a.name));
  if (!zip) throw new Error('a release nao tem um zip anexado');
  return zip;
}

const versaoDe = texto => (texto.match(/\d+(\.\d+)*([-+][\w.]+)?/) || [texto])[0];
const sha = asset => (asset.digest || '').replace(/^sha256:/, '');

const endereco = (origem, mod, asset) => `${origem}/baixar/${mod.repo}/${asset.id}/${asset.name}`;

async function montarLista(env, origem) {
  const mods = [], situacao = [];
  await Promise.all(MODS.map(async (mod, i) => {
    if (!mod.mostrar) return;
    try {
      const release = await ultimaRelease(env, mod.repo);
      const jar = escolherJar(release, mod);
      const icone = release.assets.find(a => a.name === 'icone.png');
      const versao = versaoDe(release.tag_name);
      const faltando = [];
      const dependencias = [];
      for (const dep of mod.dependencias || []) {
        const d = jarDaDependencia(release, dep);
        if (!d) { faltando.push(dep.jar + '*.jar'); continue; }
        dependencias.push({ id: dep.id, nome: dep.nome, categoria: dep.categoria, descricao: dep.descricao,
          versao: versaoDe(d.name.slice(dep.jar.length).replace(/\.jar$/, '')), tamanho: d.size,
          arquivo: endereco(origem, mod, d), sha256: sha(d) });
      }
      // sem as dependencias o jogo nao abre com o mod, entao ele nao aparece
      if (faltando.length) throw new Error('falta anexar na release: ' + faltando.join(', '));
      mods[i] = {
        id: mod.id,
        nome: mod.nome,
        descricao: mod.descricao,
        categoria: mod.categoria,
        obrigatorio: !!mod.obrigatorio,
        tamanho: jar.size,
        dependencias,
        versao,
        icone: icone ? endereco(origem, mod, icone) : '',
        mudancas: (release.body || '').split('\n').map(l => l.replace(/^\s*([-*+]|#+)\s*/, '').trim()).filter(Boolean),
        arquivo: endereco(origem, mod, jar),
        sha256: sha(jar),
      };
      situacao[i] = `${mod.repo}: ok, versao ${versao} (${jar.name})`;
    } catch (e) {
      situacao[i] = `${mod.repo}: ${e.message}`;
    }
  }));
  let textura;
  if (TEXTURA.mostrar) {
    try {
      const release = await ultimaRelease(env, TEXTURA.repo);
      const zip = escolherZip(release);
      const icone = release.assets.find(a => a.name === 'icone.png');
      const versao = versaoDe(release.tag_name);
      textura = {
        id: 'textura',
        nome: TEXTURA.nome,
        descricao: TEXTURA.descricao,
        versao,
        tamanho: zip.size,
        icone: icone ? endereco(origem, TEXTURA, icone) : '',
        arquivo: endereco(origem, TEXTURA, zip),
        sha256: sha(zip),
      };
      situacao.push(`${TEXTURA.repo}: ok, versao ${versao} (${zip.name})`);
    } catch (e) {
      situacao.push(`${TEXTURA.repo}: ${e.message}`);
    }
  }
  const linhas = situacao.filter(Boolean);
  const modpacks = await montarPacotes(env, origem, linhas);
  return { lista: { ...JANELA, mods: mods.filter(Boolean), textura, modpacks }, situacao: linhas };
}

// So entrega arquivos da ultima release de um mod listado.
async function baixar(env, repo, id) {
  if (repo === PACOTES.repo) {
    for (const p of PACOTES.lista) {
      let release;
      try { release = await releaseDoPacote(env, p.tag); } catch { continue; }
      const jar = jarsDe(release).find(a => String(a.id) === id);
      if (jar) return entregar(env, repo, jar);
    }
    return new Response('nao encontrado', { status: 404 });
  }
  const textura = TEXTURA.mostrar && repo === TEXTURA.repo;
  const mod = textura ? TEXTURA : MODS.find(m => m.repo === repo && m.mostrar);
  if (!mod) return new Response('nao encontrado', { status: 404 });
  const release = await ultimaRelease(env, repo);
  const permitidos = [textura ? escolherZip(release) : escolherJar(release, mod), ...(mod.dependencias || []).map(d => jarDaDependencia(release, d)).filter(Boolean),
    ...release.assets.filter(a => a.name === 'icone.png')];
  const asset = permitidos.find(a => String(a.id) === id);
  if (!asset) return new Response('nao encontrado', { status: 404 });
  return entregar(env, repo, asset);
}

async function entregar(env, repo, asset) {
  // o GitHub devolve um link temporario; a chave nao pode ir junto para ele
  let r = await fetch(`${API}/repos/${DONO}/${repo}/releases/assets/${asset.id}`, {
    headers: cabecalhos(env, 'application/octet-stream'),
    redirect: 'manual',
  });
  if (r.status >= 300 && r.status < 400) r = await fetch(r.headers.get('Location'));
  if (!r.ok) return new Response('o GitHub nao entregou o arquivo', { status: 502 });
  return new Response(r.body, { headers: { 'Content-Type': 'application/octet-stream', 'Content-Length': String(asset.size) } });
}

export default {
  async fetch(pedido, env) {
    const url = new URL(pedido.url);
    if (pedido.method !== 'GET') return new Response('so GET', { status: 405 });
    if (!env.GITHUB_TOKEN) return new Response('Falta criar o segredo GITHUB_TOKEN na Cloudflare.', { status: 500 });
    try {
      if (url.pathname === '/mods.json' || url.pathname === '/status') {
        const { lista, situacao } = await montarLista(env, url.origin);
        if (url.pathname === '/status') return new Response(situacao.join('\n'), { headers: { 'Content-Type': 'text/plain; charset=utf-8' } });
        return new Response(JSON.stringify(lista), { headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-cache' } });
      }
      const m = url.pathname.match(/^\/baixar\/([a-z0-9-]+)\/(\d+)\/[A-Za-z0-9._+-]+$/);
      if (m) return await baixar(env, m[1], m[2]);
      return new Response('nao encontrado', { status: 404 });
    } catch {
      return new Response('erro no intermediario', { status: 502 });
    }
  },
};
