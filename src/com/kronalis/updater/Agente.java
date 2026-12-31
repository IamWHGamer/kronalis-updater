package com.kronalis.updater;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Entra pelo -javaagent e roda antes de o Fabric olhar a pasta mods. Abre a tela em outro processo
 * (para nao misturar Swing com a janela do jogo) e espera ela fechar.
 */
public final class Agente {
	private Agente() {
	}

	public static void premain(String args) {
		try {
			File jar = new File(Agente.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			String java = System.getProperty("java.home") + File.separator + "bin" + File.separator;
			File javaw = new File(java + "javaw.exe");
			List<String> cmd = new ArrayList<>();
			cmd.add(javaw.exists() ? javaw.getPath() : java + "java");
			cmd.add("-cp");
			cmd.add(jar.getPath());
			cmd.add("com.kronalis.updater.Janela");
			cmd.add(pastaDoJogo(args, System.getProperty("sun.java.command", ""), System.getProperty("user.dir")).toString());
			new ProcessBuilder(cmd).inheritIO().start().waitFor();
		} catch (Throwable e) {
			// nunca impede o jogo de abrir
			System.err.println("[Kronalis Updater] " + e);
		}
	}

	/** Ordem: argumento do agente, --gameDir do launcher, pasta atual. */
	static Path pastaDoJogo(String args, String comando, String atual) {
		if (args != null && !args.isBlank()) return Path.of(args.trim());
		int i = comando.indexOf("--gameDir ");
		if (i >= 0) {
			String resto = comando.substring(i + 10);
			int fim = resto.indexOf(" --");
			return Path.of((fim < 0 ? resto : resto.substring(0, fim)).trim());
		}
		return Path.of(atual);
	}
}
