package com.kronalis.updater;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipFile;

import javax.swing.JOptionPane;

/** Espera o jogo fechar e troca os jars baixados. */
public final class Aplicar {
	private Aplicar() {
	}

	public static void main(String[] args) {
		Path jogo = Path.of(args[0]);
		try {
			var processo = ProcessHandle.of(Long.parseLong(args[1]));
			if (processo.isPresent()) processo.get().onExit().get(60, TimeUnit.SECONDS);
			aplicar(Janela.pendentes(jogo), jogo.resolve("mods"));
		} catch (Exception e) {
			aviso("Não deu para instalar:\n" + e, JOptionPane.ERROR_MESSAGE);
		}
		aviso("Mods instalados. Abra o jogo de novo pelo launcher.", JOptionPane.INFORMATION_MESSAGE);
	}

	private static void aviso(String texto, int tipo) {
		if (!java.awt.GraphicsEnvironment.isHeadless()) JOptionPane.showMessageDialog(null, texto, "Kronalis Updater", tipo);
		System.exit(0);
	}

	static void aplicar(Path pendente, Path mods) throws Exception {
		if (!Files.isDirectory(pendente)) return;
		Files.createDirectories(mods);
		try (DirectoryStream<Path> novos = Files.newDirectoryStream(pendente, "*.jar")) {
			for (Path novo : novos) {
				String id = id(novo);
				for (Catalogo.Instalado velho : Catalogo.instalados(mods, id)) apagar(velho.jar());
				Files.move(novo, mods.resolve(novo.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}

	private static String id(Path jar) throws Exception {
		try (ZipFile z = new ZipFile(jar.toFile());
				InputStream in = z.getInputStream(z.getEntry("fabric.mod.json"))) {
			return String.valueOf(((Map<?, ?>) Json.ler(new String(in.readAllBytes(), StandardCharsets.UTF_8))).get("id"));
		}
	}

	/** O Windows pode demorar um instante para soltar o arquivo. */
	private static void apagar(Path p) throws Exception {
		for (int i = 0;; i++) {
			try {
				Files.deleteIfExists(p);
				return;
			} catch (java.io.IOException e) {
				if (i == 20) throw e;
				Thread.sleep(500);
			}
		}
	}
}
