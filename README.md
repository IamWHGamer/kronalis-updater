<div align="center">

<img src="docs/icone.png" width="120" alt="Ícone">

# Kronalis Updater

**Baixe e atualize os mods antes de o jogo abrir.**<br>
Mod Fabric ou Java agent: a janela aparece antes da tela do Minecraft.

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.4-3c8527)
![loader](https://img.shields.io/badge/loader-Fabric-dbb68a)
![Java](https://img.shields.io/badge/Java-21-e76f00)
![versão](https://img.shields.io/badge/vers%C3%A3o-1.5.0-2b7de9)

[Recursos](#-features) · [Instalar](#-instalar) · [Compilar](#-compilar)

<img src="docs/tela.png" width="760" alt="Janela do atualizador (dados de teste)">

</div>

## ✨ Features
- Caixa do pacote de textura sempre à vista, acima de "Pronto para jogar": baixa o zip da release `kronalis-textura`, substitui o antigo e já o ativa antes do jogo carregar.
- Cartões com ícone, versão instalada e botão **Baixar** ou **Atualizar**.
- Instala junto as dependências que faltarem.
- Confere o arquivo baixado (SHA-256) antes de trocar o jar antigo.
- **O que mudou** vem do texto da release; há busca por nome.
- As releases podem ficar em repositórios privados: um Worker da Cloudflare guarda a chave.
- Sem internet, o jogo abre normalmente.

## 📦 Instalar
**Simples:** coloque o `kronalis-updater.jar` na pasta `mods`. Se algo for baixado, o jogo fecha; depois abra de novo pelo launcher.

**Sem reiniciar:** acrescente também, nos argumentos da JVM do launcher, o caminho do jar:

```
-javaagent:C:\Kronalis\kronalis-updater.jar
```

## 🗂 Estrutura
- `src/com/kronalis/updater/` - agente, janela e leitura da lista
- `src/fontes/` e `src/icones/` - fontes (com licenças) e ícones
- `intermediario/worker.js` - Cloudflare Worker que monta a lista a partir das releases

## 🛠 Compilar
Precisa de um JDK 21. Preencha `src/updater.properties` com o endereço da sua lista e rode `compilar.bat` (Windows) ou `build.sh` (Linux).

## 🔧 Como mexer
- Quais mods aparecem, nomes e descrições: lista `MODS` no `worker.js`.
- A chave do GitHub (somente leitura) fica no segredo `GITHUB_TOKEN` do Worker, nunca no código.

<div align="center"><sub>Feito por <a href="https://www.twitch.tv/its_ashiko">ItsAshiko</a></sub></div>
