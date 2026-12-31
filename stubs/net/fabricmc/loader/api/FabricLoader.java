package net.fabricmc.loader.api;

/** So para compilar; no jogo vale a classe do Fabric Loader. Nao entra no jar. */
public interface FabricLoader {
	static FabricLoader getInstance() {
		return null;
	}

	java.nio.file.Path getGameDir();

	String[] getLaunchArguments(boolean sanitize);
}
