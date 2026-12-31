package net.fabricmc.loader.api.entrypoint;

/** So para compilar; no jogo vale a classe do Fabric Loader. Nao entra no jar. */
public interface PreLaunchEntrypoint {
	void onPreLaunch();
}
