package com.kronalis.updater;

import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Uso com o jar dentro da pasta mods. A esta altura o Fabric ja leu os mods, entao o que for baixado
 * fica guardado, o jogo fecha e o Aplicar troca os jars. Quem abre de novo e a pessoa, pelo launcher.
 */
public final class PreJogo implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		if (System.getProperty(Agente.MARCA) != null) return; // o -javaagent ja mostrou a janela
		boolean encerrar = false;
		try {
			Path jogo = FabricLoader.getInstance().getGameDir().toAbsolutePath();
			int saida = new ProcessBuilder(Agente.comando("Janela", jogo.toString(), "--mod")).inheritIO().start()
					.waitFor();
			if (saida == Janela.CANCELAR) encerrar = true; // fechou: so encerra
			else if (saida == Janela.INSTALAR || saida == Janela.REINICIAR) {
				new ProcessBuilder(Agente.comando("Aplicar", jogo.toString(),
						Long.toString(ProcessHandle.current().pid()))).redirectOutput(ProcessBuilder.Redirect.DISCARD)
						.redirectError(ProcessBuilder.Redirect.DISCARD).start();
				encerrar = true;
			}
		} catch (Throwable e) {
			// nunca impede o jogo de abrir
			System.err.println("[Kronalis Updater] " + e);
		}
		if (encerrar) System.exit(0);
	}
}
