package com.kronalis.updater;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;
import java.util.zip.ZipFile;

/** A lista que vem da internet e o que ja esta na pasta mods. */
final class Catalogo {
	record Mod(String id, String nome, String descricao, String versao, String icone, String arquivo, String sha256,
			List<String> mudancas, String categoria, boolean obrigatorio, long tamanho, List<Mod> dependencias) {
	}

	record Instalado(String versao, Path jar) {
	}

	/** Um modpack: mods de outras pessoas, baixados juntos. O id de cada item e o nome do arquivo. */
	record Pacote(String id, String nome, String descricao, boolean obrigatorio, List<Mod> mods) {
	}

	final List<Pacote> pacotes = new ArrayList<>();

	String titulo = "Mods do Kronalis", subtitulo = "Tudo opcional. Marque o que quiser e jogue.", logo = "", cor = "#b9a8ff",
			canto = "Minecraft 1.21.4 · Fabric";
	final List<Mod> mods = new ArrayList<>();
	/** pacote de textura do servidor, ou null */
	Mod textura;

	private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(6)).build();

	/** Endereco da lista: kronalis-updater.properties na pasta do jogo, ou o que vem dentro do jar. */
	static String endereco(Path jogo) throws IOException {
		Properties p = new Properties();
		try (InputStream in = Catalogo.class.getResourceAsStream("/updater.properties")) {
			if (in != null) p.load(in);
		}
		Path local = jogo.resolve("kronalis-updater.properties");
		if (Files.exists(local)) {
			try (InputStream in = Files.newInputStream(local)) {
				p.load(in);
			}
		}
		return p.getProperty("lista", "");
	}

	private static <T> T pegar(String url, HttpResponse.BodyHandler<T> como) throws IOException, InterruptedException {
		URI u = URI.create(url);
		// so https; http vale apenas no proprio computador, para testes
		if (!"https".equals(u.getScheme()) && !"127.0.0.1".equals(u.getHost()) && !"localhost".equals(u.getHost()))
			throw new IOException("Endereco sem https: " + url);
		HttpResponse<T> r = HTTP.send(HttpRequest.newBuilder(u).timeout(Duration.ofMinutes(5))
				.header("Cache-Control", "no-cache").build(), como);
		if (r.statusCode() != 200) throw new IOException("Resposta " + r.statusCode() + " de " + url);
		return r.body();
	}

	static byte[] bytes(String url) throws IOException, InterruptedException {
		return pegar(url, HttpResponse.BodyHandlers.ofByteArray());
	}

	private static String str(Map<?, ?> m, String k, String padrao) {
		Object v = m.get(k);
		return v == null ? padrao : String.valueOf(v);
	}

	static Catalogo ler(String json) {
		Map<?, ?> raiz = (Map<?, ?>) Json.ler(json);
		Catalogo c = new Catalogo();
		c.titulo = str(raiz, "titulo", c.titulo);
		c.subtitulo = str(raiz, "subtitulo", c.subtitulo);
		c.logo = str(raiz, "logo", "");
		c.cor = str(raiz, "cor", c.cor);
		c.canto = str(raiz, "canto", c.canto);
		if (raiz.get("textura") instanceof Map<?, ?> t && !str(t, "arquivo", "").isEmpty()) c.textura = mod(t);
		if (raiz.get("modpacks") instanceof List<?> pl) {
			for (Object o : pl) {
				Map<?, ?> m = (Map<?, ?>) o;
				List<Mod> itens = new ArrayList<>();
				if (m.get("mods") instanceof List<?> ml)
					for (Object x : ml) if (!str((Map<?, ?>) x, "arquivo", "").isEmpty()) itens.add(mod((Map<?, ?>) x));
				c.pacotes.add(new Pacote(str(m, "id", ""), str(m, "nome", ""), str(m, "descricao", ""),
						Boolean.TRUE.equals(m.get("obrigatorio")), itens));
			}
		}
		if (raiz.get("mods") instanceof List<?> l) {
			for (Object o : l) {
				Map<?, ?> m = (Map<?, ?>) o;
				if (Boolean.TRUE.equals(m.get("esconder")) || str(m, "arquivo", "").isEmpty()) continue;
				c.mods.add(mod(m));
			}
		}
		return c;
	}

	private static Mod mod(Map<?, ?> m) {
		List<String> mud = new ArrayList<>();
		if (m.get("mudancas") instanceof List<?> ml) for (Object x : ml) mud.add(String.valueOf(x));
		else if (m.get("mudancas") != null) mud.add(str(m, "mudancas", ""));
		List<Mod> deps = new ArrayList<>();
		if (m.get("dependencias") instanceof List<?> dl) for (Object x : dl) deps.add(mod((Map<?, ?>) x));
		String id = str(m, "id", "");
		long tamanho = m.get("tamanho") instanceof Number n ? n.longValue() : 0;
		return new Mod(id, str(m, "nome", id), str(m, "descricao", ""), str(m, "versao", "?"), str(m, "icone", ""),
				str(m, "arquivo", ""), str(m, "sha256", ""), mud, str(m, "categoria", ""),
				Boolean.TRUE.equals(m.get("obrigatorio")), tamanho, deps);
	}

	static Catalogo baixar(String url) throws IOException, InterruptedException {
		return ler(new String(bytes(url), StandardCharsets.UTF_8));
	}

	/** O que ja foi lido de cada jar. Vale enquanto tamanho e data nao mudarem. */
	private static final Map<String, String[]> LIDOS = new ConcurrentHashMap<>();
	private static final Map<String, String> RESUMOS = new ConcurrentHashMap<>();

	private static String chave(Path jar) throws IOException {
		BasicFileAttributes a = Files.readAttributes(jar, BasicFileAttributes.class);
		return jar.toAbsolutePath() + "|" + a.size() + "|" + a.lastModifiedTime().toMillis();
	}

	/** {id, versao} do fabric.mod.json; vazio para jar que nao e mod ou esta quebrado. */
	private static String[] ler(Path jar, String chave) {
		return LIDOS.computeIfAbsent(chave, k -> {
			try (ZipFile z = new ZipFile(jar.toFile())) {
				var e = z.getEntry("fabric.mod.json");
				if (e == null) return new String[0];
				try (InputStream in = z.getInputStream(e)) {
					Map<?, ?> m = (Map<?, ?>) Json.ler(new String(in.readAllBytes(), StandardCharsets.UTF_8));
					return new String[] { str(m, "id", ""), str(m, "version", "?") };
				}
			} catch (IOException | RuntimeException ignorado) {
				// jar quebrado de outro mod nao pode derrubar a tela
				return new String[0];
			}
		});
	}

	/** Procura na pasta mods o jar com esse id no fabric.mod.json. */
	static List<Instalado> instalados(Path mods, String id) throws IOException {
		List<Instalado> achados = new ArrayList<>();
		if (!Files.isDirectory(mods)) return achados;
		try (DirectoryStream<Path> jars = Files.newDirectoryStream(mods, "*.jar")) {
			for (Path jar : jars) {
				String[] info = ler(jar, chave(jar));
				if (info.length == 2 && id.equals(info[0])) achados.add(new Instalado(info[1], jar));
			}
		}
		return achados;
	}

	static boolean mesmoArquivo(Path jar, String sha256) {
		if (sha256.isEmpty()) return false;
		try {
			String chave = chave(jar);
			String feito = RESUMOS.get(chave);
			if (feito == null) {
				try (InputStream in = Files.newInputStream(jar)) {
					MessageDigest sha = MessageDigest.getInstance("SHA-256");
					byte[] buf = new byte[65536];
					for (int n; (n = in.read(buf)) > 0;) sha.update(buf, 0, n);
					feito = HexFormat.of().formatHex(sha.digest());
				}
				RESUMOS.put(chave, feito);
			}
			return feito.equalsIgnoreCase(sha256);
		} catch (IOException | java.security.NoSuchAlgorithmException e) {
			return false;
		}
	}

	/** O arquivo exato ja esta na pasta? So calcula o resumo dos jars com o mesmo tamanho. */
	static boolean temArquivo(Path pasta, Mod m) throws IOException {
		if (!Files.isDirectory(pasta)) return false;
		try (DirectoryStream<Path> jars = Files.newDirectoryStream(pasta, "*.jar")) {
			for (Path jar : jars) {
				if (m.tamanho() > 0 && Files.size(jar) != m.tamanho()) continue;
				if (m.sha256().isEmpty() ? jar.getFileName().toString().equals(m.id()) : mesmoArquivo(jar, m.sha256()))
					return true;
			}
		}
		return false;
	}

	/** Item de modpack: so depois de baixar se sabe o id, para tirar a outra versao do mesmo mod. */
	static void instalarDoPacote(Path pastaMods, Mod mod, IntConsumer progresso) throws Exception {
		Files.createDirectories(pastaMods);
		String nome = mod.id();
		if (!nome.matches("[A-Za-z0-9._+-]+\\.jar")) throw new IOException("Nome de arquivo invalido: " + nome);
		Path temp = pastaMods.resolve(nome + ".baixando");
		try {
			receber(mod, temp, progresso);
			String[] info = ler(temp, chave(temp));
			if (info.length == 2) for (Instalado velho : instalados(pastaMods, info[0])) Files.delete(velho.jar());
			Files.move(temp, pastaMods.resolve(nome), StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	enum Estado {
		EM_DIA, FALTA, VELHO
	}

	/** Dependencia so vale se for o mesmo arquivo publicado (os ports tem o mesmo numero do original). */
	static Estado estado(Path mods, Mod m, boolean dependencia) throws IOException {
		List<Instalado> tem = instalados(mods, m.id());
		if (tem.isEmpty()) return Estado.FALTA;
		if (tem.size() != 1) return Estado.VELHO;
		boolean igual = mesmoArquivo(tem.get(0).jar(), m.sha256());
		boolean versao = tem.get(0).versao().equals(m.versao());
		return igual || versao && (!dependencia || m.sha256().isEmpty()) ? Estado.EM_DIA : Estado.VELHO;
	}

	/** Baixa, confere e so entao troca o jar antigo pelo novo. */
	static void instalar(Path pastaMods, Mod mod, IntConsumer progresso) throws Exception {
		Files.createDirectories(pastaMods);
		String nome = new File(URI.create(mod.arquivo()).getPath()).getName();
		if (!nome.matches("[A-Za-z0-9._+-]+\\.jar")) throw new IOException("Nome de arquivo invalido: " + nome);
		Path temp = pastaMods.resolve(nome + ".baixando");
		try {
			receber(mod, temp, progresso);
			for (Instalado velho : instalados(pastaMods, mod.id())) Files.delete(velho.jar());
			Files.move(temp, pastaMods.resolve(nome), StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/** Baixa para um arquivo temporario e confere o conteudo. */
	static void receber(Mod mod, Path temp, IntConsumer progresso) throws Exception {
		MessageDigest sha = MessageDigest.getInstance("SHA-256");
		try (InputStream in = pegar(mod.arquivo(), HttpResponse.BodyHandlers.ofInputStream());
				var out = Files.newOutputStream(temp)) {
			byte[] buf = new byte[65536];
			long total = 0;
			for (int n; (n = in.read(buf)) > 0;) {
				out.write(buf, 0, n);
				sha.update(buf, 0, n);
				total += n;
				progresso.accept((int) (total / 1024));
			}
		}
		String feito = HexFormat.of().formatHex(sha.digest());
		if (!mod.sha256().isEmpty() && !feito.equalsIgnoreCase(mod.sha256()))
			throw new IOException("O arquivo baixado de " + mod.nome() + " veio diferente do esperado.");
	}
}
