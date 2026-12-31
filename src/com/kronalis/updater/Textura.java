package com.kronalis.updater;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * O pacote de textura do servidor. Fica sempre com o mesmo nome em resourcepacks (uma versao nova
 * substitui a antiga) e e ligado no options.txt, que o jogo so le depois desta janela.
 */
final class Textura {
	static final String ARQUIVO = "KronalisTextura.zip";
	private static final String ENTRADA = "file/" + ARQUIVO;

	private Textura() {
	}

	static Path caminho(Path jogo) {
		return jogo.resolve("resourcepacks").resolve(ARQUIVO);
	}

	static Catalogo.Estado estado(Path jogo, Catalogo.Mod t) throws IOException {
		Path zip = caminho(jogo);
		if (!Files.exists(zip)) return Catalogo.Estado.FALTA;
		boolean igual = t.sha256().isEmpty() ? Files.size(zip) == t.tamanho() : Catalogo.mesmoArquivo(zip, t.sha256());
		return igual ? Catalogo.Estado.EM_DIA : Catalogo.Estado.VELHO;
	}

	static boolean ativa(Path jogo) {
		try {
			return lista(linhas(jogo), "resourcePacks").contains(ENTRADA);
		} catch (IOException | RuntimeException e) {
			return false;
		}
	}

	/** Liga o pacote por cima dos outros. Vai tambem em incompativeis para o jogo nao desligar sozinho. */
	static void ativar(Path jogo) throws IOException {
		Path arquivo = jogo.resolve("options.txt");
		List<String> linhas = linhas(jogo);
		if (linhas.isEmpty()) linhas.add("version:4189"); // 1.21.4; o resto o jogo completa
		for (String chave : new String[] { "resourcePacks", "incompatibleResourcePacks" }) {
			List<String> packs = lista(linhas, chave);
			if (packs.isEmpty() && chave.equals("resourcePacks")) packs.addAll(List.of("vanilla", "fabric"));
			packs.remove(ENTRADA);
			packs.add(ENTRADA);
			StringBuilder json = new StringBuilder(chave).append(":[");
			for (int i = 0; i < packs.size(); i++) {
				if (i > 0) json.append(',');
				json.append('"').append(packs.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
			}
			json.append(']');
			int onde = indice(linhas, chave);
			if (onde < 0) linhas.add(json.toString());
			else linhas.set(onde, json.toString());
		}
		Files.write(arquivo, linhas, StandardCharsets.UTF_8);
	}

	private static List<String> linhas(Path jogo) throws IOException {
		Path arquivo = jogo.resolve("options.txt");
		return Files.exists(arquivo) ? new ArrayList<>(Files.readAllLines(arquivo, StandardCharsets.UTF_8)) : new ArrayList<>();
	}

	private static int indice(List<String> linhas, String chave) {
		for (int i = 0; i < linhas.size(); i++) if (linhas.get(i).startsWith(chave + ":")) return i;
		return -1;
	}

	private static List<String> lista(List<String> linhas, String chave) {
		List<String> l = new ArrayList<>();
		int i = indice(linhas, chave);
		if (i >= 0 && Json.ler(linhas.get(i).substring(chave.length() + 1)) instanceof List<?> itens)
			for (Object o : itens) l.add(String.valueOf(o));
		return l;
	}
}
