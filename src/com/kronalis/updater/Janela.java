package com.kronalis.updater;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import javax.imageio.ImageIO;
import com.kronalis.updater.Catalogo.Estado;
import javax.swing.event.DocumentListener;
import javax.swing.event.DocumentEvent;
import javax.swing.JTextField;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.io.IOException;
import java.awt.Insets;
import java.awt.GridBagLayout;
import java.awt.GridBagConstraints;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;

/** A janela. Cada mod tem seu botao; JOGAR abre o jogo; o x encerra sem abrir. */
public final class Janela {
	static final Color FUNDO = new Color(0x120e24), CARTAO = new Color(0x1d1739), LINHA = new Color(0x382c66),
			BORDA = new Color(0x7a55e0), TEXTO = new Color(0xf1edff), FRACO = new Color(0xbeb4e0),
			APAGADO = new Color(0x948ab8), AVISO = new Color(0xf2a0d8), BOM = new Color(0x9fe8b4);
	private static final Color[] LADRILHOS = { new Color(0x6d45d6), new Color(0x9b3fb8), new Color(0x4b4fc4),
			new Color(0x7a3a9e) };
	static final int LARGURA = 1180;
	/** Cartao de mod: largura, altura normal e a menor altura (em telas baixas), e o vao entre eles. */
	private static final int CARTAO_L = 222, CARTAO_A = 182, CARTAO_MIN = 152, VAO = 12;
	/** A janela cresce ate esta quantidade de fileiras (9 mods); passou disso, aparece a rolagem. */
	private static final int COLUNAS = 3, FILEIRAS = 3;
	/** Tudo que nao e cartao na altura da janela: topo, titulo e rodape. */
	private static final int MOLDURA = 276;
	/** Codigos de saida: fechar e instalar (botao de jogar); fechar e instalar (fechou no x). */
	static final int REINICIAR = 10, INSTALAR = 12;
	/** Codigo de saida: a pessoa fechou a janela, entao o jogo nao deve abrir. */
	static final int CANCELAR = 11;

	static Path pendentes(Path jogo) {
		return jogo.resolve("kronalis-updater").resolve("pendente");
	}
	private static final Font TITULO = fonte("titulo.ttf", Font.BOLD), NORMAL = fonte("texto.ttf", Font.PLAIN),
			FORTE = fonte("forte.ttf", Font.BOLD);

	private final Path mods;
	/** null no modo -javaagent: os jars vao direto para mods. */
	private final Path pendente;
	private final Catalogo cat;
	private final Color cor;
	private final Map<String, Catalogo.Mod> dependencias = new LinkedHashMap<>();
	private final Map<String, BufferedImage> icones = new HashMap<>();
	private final Map<String, JButton> andamentos = new HashMap<>();
	private final Set<String> ocupados = new LinkedHashSet<>();
	private final ExecutorService fila = Executors.newSingleThreadExecutor();
	private final JPanel grade = new JPanel(new GridBagLayout());
	/** pacote de textura, na barra da esquerda: aparece em todas as abas */
	private final JPanel textura = new JPanel(new BorderLayout()) {
		@Override
		public Dimension getMaximumSize() { // nao estica para ocupar a barra
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}
	};
	private int alturaCartao = CARTAO_A;
	private final JLabel titulo = rotulo("", TITULO, 26, TEXTO), subtitulo = rotulo("", NORMAL, 14, FRACO),
			resumo = rotulo("", NORMAL, 13, FRACO), pronto = rotulo("", FORTE, 13, BOM);
	private final JScrollPane rolagem;
	private final JButton jogar;
	private static final int MODS = 0, PACOTES = 1, DEPS = 2;
	private final JPanel novidades = new Arredondado(CARTAO, LINHA, 14, 1);
	private JTextField busca;
	private int secao = MODS;
	final Arredondado raiz = new Arredondado(FUNDO, BORDA, 22, 2);
	private Runnable fechar = () -> {
	};
	/** querJogar: apertou o botao. fechada: a janela chegou a abrir e foi fechada. */
	private boolean querJogar, fechada, rodarDepois;

	public static void main(String[] args) throws Exception {
		System.setProperty("awt.useSystemAAFontSettings", "on");
		System.setProperty("swing.aatext", "true");
		Path jogo = Path.of(args.length > 0 ? args[0] : ".");
		Catalogo cat;
		try {
			String url = Catalogo.endereco(jogo);
			if (url.isEmpty()) return;
			cat = Catalogo.baixar(url);
		} catch (Exception e) {
			System.err.println("[Kronalis Updater] sem a lista agora: " + e);
			return; // sem internet, o jogo abre normalmente
		}
		if (cat.mods.isEmpty() && cat.textura == null && cat.pacotes.isEmpty()) return;
		CountDownLatch fim = new CountDownLatch(1);
		Janela[] aberta = new Janela[1];
		SwingUtilities.invokeAndWait(() -> {
			try {
				Janela j = new Janela(jogo.resolve("mods"), cat,
						args.length > 1 && args[1].equals("--mod") ? pendentes(jogo) : null);
				aberta[0] = j;
				JFrame f = new JFrame(cat.titulo);
				BufferedImage logo = logo(cat);
				if (logo != null) f.setIconImage(logo);
				f.setUndecorated(true); // sem a moldura do Windows, para os cantos ficarem redondos
				java.awt.Rectangle area = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
				f.setSize(Math.min(LARGURA, area.width), j.ajustar(area.height));
				f.setBackground(FUNDO);
				f.setShape(new RoundRectangle2D.Double(0, 0, f.getWidth(), f.getHeight(), 44, 44));
				f.setContentPane(j.raiz);
				f.setLocationRelativeTo(null);
				f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
				f.addWindowListener(new WindowAdapter() {
					@Override
					public void windowClosed(WindowEvent e) {
						j.fechada = true;
						fim.countDown();
					}
				});
				arrastar(j.raiz, f);
				j.fechar = f::dispose;
				f.setVisible(true);
				f.toFront();
			} catch (Exception e) {
				System.err.println("[Kronalis Updater] " + e);
				fim.countDown();
			}
		});
		fim.await();
		Janela j = aberta[0];
		// mods ja baixados sao instalados mesmo fechando no x
		boolean desistiu = j != null && j.fechada && !j.querJogar;
		int saida = j == null ? 0 : j.temPendente() ? desistiu ? INSTALAR : REINICIAR : desistiu ? CANCELAR : 0;
		System.exit(saida);
	}

	/** Altura da janela para a quantidade de mods; em tela baixa os cartoes encolhem antes de precisar rolar. */
	int ajustar(int tela) {
		int fileiras = Math.max(2, Math.min(FILEIRAS, (cat.mods.size() + COLUNAS - 1) / COLUNAS));
		int cabe = (tela - MOLDURA - VAO * (fileiras - 1)) / fileiras;
		alturaCartao = Math.max(CARTAO_MIN, Math.min(CARTAO_A, cabe));
		mostrar(secao);
		return Math.min(tela, MOLDURA + alturaCartao * fileiras + VAO * (fileiras - 1));
	}

	boolean temPendente() {
		if (pendente == null || !java.nio.file.Files.isDirectory(pendente)) return false;
		try (var s = java.nio.file.Files.list(pendente)) {
			return s.anyMatch(p -> p.toString().endsWith(".jar"));
		} catch (IOException e) {
			return false;
		}
	}

	Janela(Path mods, Catalogo cat) throws Exception {
		this(mods, cat, null);
	}

	Janela(Path mods, Catalogo cat, Path pendente) throws Exception {
		this.mods = mods;
		this.pendente = pendente;
		this.cat = cat;
		cor = cor(cat.cor);
		for (Catalogo.Mod m : cat.mods) for (Catalogo.Mod d : m.dependencias()) dependencias.putIfAbsent(d.id(), d);
		grade.setOpaque(false);
		raiz.setLayout(new BorderLayout());
		raiz.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));

		// topo: nome do programa, titulo, busca, minimizar e fechar
		JPanel topo = linha();
		topo.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINHA),
				BorderFactory.createEmptyBorder(14, 26, 14, 16)));
		BufferedImage logo = logo(cat);
		topo.add(new JLabel(new ImageIcon(logo != null ? redondo(logo, 44) : letras("K", LADRILHOS[0]))));
		topo.add(Box.createHorizontalStrut(14));
		JPanel nomes = coluna();
		nomes.add(rotulo("Kronalis Updater", TITULO, 19, TEXTO));
		nomes.add(Box.createVerticalStrut(2));
		nomes.add(rotulo(cat.canto, NORMAL, 12, APAGADO));
		topo.add(nomes);
		topo.add(Box.createHorizontalGlue());
		topo.add(campoDeBusca());
		topo.add(Box.createHorizontalStrut(22));
		JButton menor = link("\u2013", 22, FRACO);
		menor.setToolTipText("Minimizar");
		menor.addActionListener(e -> {
			if (SwingUtilities.getWindowAncestor(raiz) instanceof JFrame f) f.setState(JFrame.ICONIFIED);
		});
		topo.add(menor);
		topo.add(Box.createHorizontalStrut(18));
		JButton x = link("\u00d7", 24, FRACO);
		x.setToolTipText("Fechar sem abrir o jogo");
		x.addActionListener(e -> {
			if (ocupados.isEmpty()) fechar.run();
		});
		topo.add(x);
		raiz.add(topo, BorderLayout.NORTH);

		// lado esquerdo
		JPanel lado = coluna();
		lado.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, LINHA),
				BorderFactory.createEmptyBorder(16, 8, 16, 8)));
		lado.add(aba("Meus Mods", MODS));
		lado.add(Box.createVerticalStrut(6));
		if (!cat.pacotes.isEmpty()) {
			lado.add(aba("Modpacks", PACOTES));
			lado.add(Box.createVerticalStrut(6));
		}
		if (!dependencias.isEmpty()) lado.add(aba("Depend\u00eancias", DEPS));
		lado.add(Box.createVerticalGlue());
		pronto.setBorder(BorderFactory.createEmptyBorder(0, 14, 4, 0));
		pronto.setAlignmentX(Component.LEFT_ALIGNMENT);
		textura.setOpaque(false);
		textura.setAlignmentX(Component.LEFT_ALIGNMENT);
		lado.add(textura);
		lado.add(Box.createVerticalStrut(14));
		lado.add(pronto);
		lado.setPreferredSize(new Dimension(196, 0));
		raiz.add(lado, BorderLayout.WEST);

		// meio
		JPanel meio = new JPanel(new BorderLayout(0, 18));
		meio.setOpaque(false);
		meio.setBorder(BorderFactory.createEmptyBorder(24, 26, 12, 16));
		JPanel cabeca = coluna();
		cabeca.add(titulo);
		cabeca.add(Box.createVerticalStrut(5));
		cabeca.add(subtitulo);
		meio.add(cabeca, BorderLayout.NORTH);
		JPanel cima = new JPanel(new BorderLayout());
		cima.setBackground(FUNDO);
		cima.add(grade, BorderLayout.WEST);
		JPanel alto = new JPanel(new BorderLayout());
		alto.setBackground(FUNDO);
		alto.add(cima, BorderLayout.NORTH);
		rolagem = new JScrollPane(alto, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
				JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		rolagem.setBorder(null);
		rolagem.setOpaque(false);
		rolagem.getViewport().setBackground(FUNDO);
		barra(rolagem.getVerticalScrollBar());
		rolagem.getVerticalScrollBar().setUnitIncrement(32);
		meio.add(rolagem, BorderLayout.CENTER);
		montarNovidades();
		meio.add(novidades, BorderLayout.EAST);

		// rodape
		JPanel baixo = linha();
		baixo.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, LINHA),
				BorderFactory.createEmptyBorder(16, 26, 18, 26)));
		baixo.add(resumo);
		baixo.add(Box.createHorizontalGlue());
		jogar = botao("JOGAR MINECRAFT", Estilo.CHEIO, 16, 300, 50);
		jogar.addActionListener(e -> { // abre com o que ja esta instalado
			if (!obrigatorias().isEmpty()) {
				perguntar();
				return;
			}
			abrirJogo();
		});
		baixo.add(jogar);

		JPanel direita = new JPanel(new BorderLayout());
		direita.setOpaque(false);
		direita.add(meio, BorderLayout.CENTER);
		direita.add(baixo, BorderLayout.SOUTH);
		raiz.add(direita, BorderLayout.CENTER);
		mostrar(MODS);
	}

	private JComponent campoDeBusca() {
		Arredondado caixa = new Arredondado(CARTAO, LINHA, 10, 1);
		caixa.setLayout(new BorderLayout());
		caixa.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
		busca = new JTextField() {
			@Override
			protected void paintComponent(Graphics g0) {
				super.paintComponent(g0);
				if (!getText().isEmpty()) return;
				Graphics2D g = liso(g0);
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				g.setColor(APAGADO);
				g.setFont(getFont());
				g.drawString("Buscar mods...", 0, (getHeight() + g.getFontMetrics().getAscent()) / 2 - 2);
				g.dispose();
			}
		};
		busca.setOpaque(false);
		busca.setBorder(null);
		busca.setForeground(TEXTO);
		busca.setCaretColor(TEXTO);
		busca.setFont(NORMAL.deriveFont(14f));
		busca.getDocument().addDocumentListener(new DocumentListener() {
			public void insertUpdate(DocumentEvent e) {
				mostrar(secao);
			}

			public void removeUpdate(DocumentEvent e) {
				mostrar(secao);
			}

			public void changedUpdate(DocumentEvent e) {
			}
		});
		caixa.add(busca);
		fixar(caixa, 260, 38);
		return caixa;
	}

	private JButton aba(String texto, int esta) {
		JButton b = new JButton(texto) {
			@Override
			protected void paintComponent(Graphics g0) {
				Graphics2D g = liso(g0);
				if (secao == esta) {
					g.setColor(CARTAO);
					g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
					g.setColor(cor);
					g.fillRoundRect(0, 8, 4, getHeight() - 16, 4, 4);
				}
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				g.setColor(secao == esta ? TEXTO : FRACO);
				g.setFont(getFont());
				g.drawString(getText(), 18, (getHeight() + g.getFontMetrics().getAscent()) / 2 - 2);
				g.dispose();
			}
		};
		b.setContentAreaFilled(false);
		b.setBorderPainted(false);
		b.setFocusPainted(false);
		b.setFont(FORTE.deriveFont(14f));
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		b.setAlignmentX(Component.LEFT_ALIGNMENT);
		fixar(b, 180, 42);
		b.addActionListener(e -> {
			rolagem.getVerticalScrollBar().setValue(0);
			mostrar(esta);
		});
		return b;
	}

	/** Refaz os cartoes, o resumo e o rodape. */
	void mostrar(int qual) {
		secao = qual;
		boolean deps = qual == DEPS;
		novidades.setVisible(qual == MODS && temNovidades());
		int posicao = rolagem.getVerticalScrollBar().getValue();
		String filtro = busca.getText().trim().toLowerCase();
		List<Catalogo.Mod> todos = deps ? new ArrayList<>(dependencias.values()) : qual == PACOTES ? List.of() : cat.mods;
		grade.removeAll();
		int n = 0;
		for (int i = 0; i < todos.size(); i++) {
			Catalogo.Mod m = todos.get(i);
			if (!filtro.isEmpty() && !(m.nome() + " " + m.categoria() + " " + m.descricao()).toLowerCase().contains(filtro))
				continue;
			GridBagConstraints c = new GridBagConstraints();
			int colunas = qual == MODS && temNovidades() ? COLUNAS : 4;
			c.gridx = n % colunas;
			c.gridy = n / colunas;
			c.insets = new Insets(c.gridy == 0 ? 0 : VAO, c.gridx == 0 ? 0 : VAO, 0, 0);
			c.anchor = GridBagConstraints.NORTHWEST;
			try {
				grade.add(cartao(m, deps, LADRILHOS[i % LADRILHOS.length]), c);
				n++;
			} catch (Exception e) {
				System.err.println("[Kronalis Updater] " + m.nome() + ": " + e);
			}
		}
		textura.removeAll();
		if (cat.textura != null) {
			try {
				textura.add(caixaDaTextura(cat.textura));
			} catch (IOException e) {
				System.err.println("[Kronalis Updater] textura: " + e);
			}
		}
		if (qual == PACOTES) {
			for (Catalogo.Pacote p : cat.pacotes) {
				GridBagConstraints c = new GridBagConstraints();
				c.gridx = n % 3;
				c.gridy = n / 3;
				c.insets = new Insets(c.gridy == 0 ? 0 : 16, c.gridx == 0 ? 0 : 16, 0, 0);
				c.anchor = GridBagConstraints.NORTHWEST;
				grade.add(cartaoDoPacote(p, filtro), c);
				n++;
			}
		}
		titulo.setText(qual == PACOTES ? "Modpacks" : deps ? "Depend\u00eancias" : cat.titulo);
		subtitulo.setText(qual == PACOTES ? "Mods de outras pessoas, separados por uso \u2022 baixe o pacote inteiro ou um por um"
				: deps ? "Instaladas junto com o mod que precisa delas \u2022 " + n + " em exibi\u00e7\u00e3o"
				: cat.subtitulo + " \u2022 " + n + " em exibi\u00e7\u00e3o");
		resumir();
		raiz.revalidate();
		raiz.repaint();
		SwingUtilities.invokeLater(() -> rolagem.getVerticalScrollBar().setValue(posicao));
	}

	private boolean temNovidades() {
		return cat.mods.stream().anyMatch(m -> !m.mudancas().isEmpty());
	}

	/** Coluna da direita: o que mudou em cada um dos meus mods. */
	private void montarNovidades() {
		novidades.setLayout(new BorderLayout(0, 10));
		novidades.setBorder(BorderFactory.createEmptyBorder(16, 16, 14, 8));
		novidades.add(rotulo("Change Logs", TITULO, 16, TEXTO), BorderLayout.NORTH);
		JPanel lista = coluna();
		for (Catalogo.Mod m : cat.mods) {
			if (m.mudancas().isEmpty()) continue;
			por(lista, texto(m.nome(), FORTE, 13, TEXTO, 180, 2));
			por(lista, rotulo("v" + m.versao(), NORMAL, 12, cor));
			lista.add(Box.createVerticalStrut(5));
			for (String linha : m.mudancas()) {
				por(lista, texto("\u2022 " + linha, NORMAL, 12, FRACO, 180, 12));
				lista.add(Box.createVerticalStrut(3));
			}
			lista.add(Box.createVerticalStrut(14));
		}
		novidades.add(rolavel(lista), BorderLayout.CENTER);
		novidades.setPreferredSize(new Dimension(222, 0));
	}

	private JScrollPane rolavel(JPanel conteudo) {
		JPanel alto = new JPanel(new BorderLayout());
		alto.setOpaque(false);
		alto.add(conteudo, BorderLayout.NORTH);
		JScrollPane s = new JScrollPane(alto, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		s.setBorder(null);
		s.setOpaque(false);
		s.getViewport().setOpaque(false);
		barra(s.getVerticalScrollBar());
		return s;
	}

	/** Ja esta na pasta mods, ou baixado esperando o jogo fechar. */
	private boolean tem(Catalogo.Mod item) {
		try {
			return Catalogo.temArquivo(mods, item) || pendente != null && Catalogo.temArquivo(pendente, item);
		} catch (IOException e) {
			return false;
		}
	}

	private JPanel cartaoDoPacote(Catalogo.Pacote p, String filtro) {
		JPanel c = new Arredondado(CARTAO, LINHA, 14, 1);
		c.setLayout(new BorderLayout(0, 12));
		c.setBorder(BorderFactory.createEmptyBorder(18, 16, 16, 10));
		// a lista de dentro rola sozinha, entao o cartao nunca passa da janela
		int livre = rolagem.getViewport().getHeight();
		fixar(c, 292, livre > 200 ? Math.min(500, livre) : 500);
		boolean ocupado = ocupados.contains("pacote:" + p.id());
		List<Catalogo.Mod> faltam = p.mods().stream().filter(m -> !tem(m)).toList();

		JPanel cabeca = coluna();
		por(cabeca, rotulo(p.nome(), TITULO, 18, TEXTO));
		cabeca.add(Box.createVerticalStrut(8));
		por(cabeca, etiqueta(p.obrigatorio() ? "Obrigat\u00f3rio" : "Opcional",
				p.obrigatorio() ? new Color(0xf2a0d8) : cor, new Color(0x1a1233)));
		cabeca.add(Box.createVerticalStrut(8));
		por(cabeca, texto(p.descricao(), NORMAL, 13, FRACO, 260, 2));
		cabeca.add(Box.createVerticalStrut(6));
		por(cabeca, rotulo(p.mods().size() + " mods \u2022 " + (p.mods().size() - faltam.size()) + " instalado(s)",
				NORMAL, 12, APAGADO));
		c.add(cabeca, BorderLayout.NORTH);

		JPanel lista = coluna();
		for (Catalogo.Mod m : p.mods()) {
			if (!filtro.isEmpty() && !m.nome().toLowerCase().contains(filtro)) continue;
			boolean ok = !faltam.contains(m);
			JPanel linha = linha();
			JPanel nomes = coluna();
			JLabel nome = rotulo(m.nome(), FORTE, 12, TEXTO);
			fixar(nome, 190, 16);
			nome.setToolTipText(m.nome());
			por(nomes, nome);
			por(nomes, rotulo(tamanho(m.tamanho()), NORMAL, 11, APAGADO));
			linha.add(nomes);
			linha.add(Box.createHorizontalGlue());
			if (ok) linha.add(rotulo("\u2713", FORTE, 14, BOM));
			else {
				JButton um = link("baixar", 12, cor);
				um.setEnabled(!ocupado);
				um.addActionListener(e -> instalarDoPacote(p, List.of(m)));
				linha.add(um);
			}
			linha.add(Box.createHorizontalStrut(8));
			linha.setBorder(BorderFactory.createEmptyBorder(0, 0, 9, 0));
			por(lista, linha);
		}
		c.add(rolavel(lista), BorderLayout.CENTER);

		JButton b;
		if (ocupado) {
			b = botao("Baixando...", Estilo.APAGADO, 13, 260, 40);
			andamentos.put("pacote:" + p.id(), b);
		} else if (faltam.isEmpty()) {
			b = botao("\u2713  Tudo instalado", Estilo.APAGADO, 13, 260, 40);
		} else {
			b = botao("BAIXAR " + (faltam.size() == p.mods().size() ? "PACOTE" : "O QUE FALTA") + " \u2022 "
					+ tamanho(faltam.stream().mapToLong(Catalogo.Mod::tamanho).sum()), Estilo.CHEIO, 13, 260, 40);
			b.addActionListener(e -> instalarDoPacote(p, faltam));
		}
		JPanel pe = coluna();
		por(pe, b);
		c.add(pe, BorderLayout.SOUTH);
		return c;
	}

	private void instalarDoPacote(Catalogo.Pacote p, List<Catalogo.Mod> itens) {
		String chave = "pacote:" + p.id();
		if (!ocupados.add(chave)) return;
		mostrar(secao);
		long total = itens.stream().mapToLong(Catalogo.Mod::tamanho).sum();
		fila.submit(() -> {
			String erro = null;
			long[] antes = { 0 };
			try {
				for (Catalogo.Mod item : itens) {
					if (tem(item)) continue; // o mesmo arquivo pode estar em dois pacotes
					Catalogo.instalarDoPacote(pendente == null ? mods : pendente, item, kb -> SwingUtilities.invokeLater(() -> {
						resumo.setText("Baixando " + item.nome() + ": " + tamanho(kb * 1024L) + " de " + tamanho(item.tamanho()));
						JButton b = andamentos.get(chave);
						if (b != null && total > 0) b.setText(Math.min(100, (antes[0] + kb * 1024L) * 100 / total) + "%");
					}));
					long feito = item.tamanho();
					SwingUtilities.invokeLater(() -> antes[0] += feito);
				}
			} catch (Exception e) {
				erro = e.getMessage();
			}
			String falha = erro;
			SwingUtilities.invokeLater(() -> {
				ocupados.remove(chave);
				andamentos.remove(chave);
				mostrar(secao);
				if (falha != null) aviso("N\u00e3o deu para baixar o pacote " + p.nome(), falha);
			});
		});
	}

	/** Pacote de textura na barra da esquerda, sempre a vista. A borda acende quando falta fazer algo. */
	private JPanel caixaDaTextura(Catalogo.Mod t) throws IOException {
		Path jogo = mods.toAbsolutePath().getParent();
		Estado estado = Textura.estado(jogo, t);
		boolean desligada = estado == Estado.EM_DIA && !Textura.ativa(jogo), certo = estado == Estado.EM_DIA && !desligada;
		JPanel c = new Arredondado(CARTAO, certo ? LINHA : AVISO, 14, 1);
		c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
		c.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		c.setToolTipText(t.descricao());
		BufferedImage icone = icones.computeIfAbsent("textura", id -> {
			BufferedImage i = imagem(t.icone());
			return i == null ? null : redondo(i, 40);
		});
		JPanel cabeca = linha();
		cabeca.add(new JLabel(new ImageIcon(icone != null ? icone : ampliar(letras(t.nome(), LADRILHOS[1]), 40))));
		cabeca.add(Box.createHorizontalStrut(10));
		cabeca.add(texto(t.nome(), TITULO, 14, TEXTO, 104, 2));
		por(c, cabeca);
		c.add(Box.createVerticalStrut(10));
		String linha1 = desligada ? "Desligada no jogo" : certo ? "Vers\u00e3o " + t.versao() + " em uso"
				: estado == Estado.FALTA ? "N\u00e3o instalada" : "Tem vers\u00e3o nova";
		por(c, texto(linha1, FORTE, 12, certo ? BOM : AVISO, 154, 2));
		if (!certo && !desligada) {
			c.add(Box.createVerticalStrut(2));
			por(c, texto("v" + t.versao() + " \u2022 " + tamanho(t.tamanho()), NORMAL, 12, APAGADO, 154, 2));
		}
		c.add(Box.createVerticalStrut(10));
		JButton b;
		if (ocupados.contains("textura")) {
			b = botao("Baixando...", Estilo.APAGADO, 12, 154, 32);
			andamentos.put("textura", b);
		} else if (desligada) {
			b = botao("ATIVAR", Estilo.CLARO, 13, 154, 32);
			b.addActionListener(e -> {
				try {
					Textura.ativar(jogo);
				} catch (IOException | RuntimeException erro) {
					aviso("N\u00e3o deu para ativar a textura", erro.getMessage());
				}
				mostrar(secao);
			});
		} else if (certo) {
			b = botao("\u2713  Tudo em dia", Estilo.APAGADO, 12, 154, 32);
		} else {
			b = botao(estado == Estado.FALTA ? "BAIXAR" : "ATUALIZAR", estado == Estado.FALTA ? Estilo.CHEIO : Estilo.CLARO, 13, 154, 32);
			b.addActionListener(e -> instalarTextura(t));
		}
		por(c, b);
		return c;
	}

	private void instalarTextura(Catalogo.Mod t) {
		if (!ocupados.add("textura")) return;
		mostrar(secao);
		Path jogo = mods.toAbsolutePath().getParent();
		fila.submit(() -> {
			String erro = null;
			try {
				Path zip = Textura.caminho(jogo), temp = zip.resolveSibling(Textura.ARQUIVO + ".baixando");
				java.nio.file.Files.createDirectories(zip.getParent());
				try {
					Catalogo.receber(t, temp, kb -> SwingUtilities.invokeLater(() -> {
						resumo.setText("Baixando " + t.nome() + ": " + tamanho(kb * 1024L)
								+ (t.tamanho() > 0 ? " de " + tamanho(t.tamanho()) : ""));
						JButton b = andamentos.get("textura");
						if (b != null && t.tamanho() > 0) b.setText(Math.min(100, kb * 102400L / t.tamanho()) + "%");
					}));
					java.nio.file.Files.move(temp, zip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				} finally {
					java.nio.file.Files.deleteIfExists(temp);
				}
				Textura.ativar(jogo);
			} catch (Exception e) {
				erro = e.getMessage();
			}
			String falha = erro;
			SwingUtilities.invokeLater(() -> {
				ocupados.remove("textura");
				andamentos.remove("textura");
				mostrar(secao);
				if (falha != null) {
					rodarDepois = false;
					aviso("N\u00e3o deu para instalar " + t.nome(), falha);
				}
			});
		});
	}

	/** Estado do mod contando as dependencias: falta alguma, o cartao nao fica em dia. */
	private Estado estado(Catalogo.Mod m, boolean dependencia) throws IOException {
		Estado e = um(m, dependencia);
		if (e == Estado.EM_DIA)
			for (Catalogo.Mod d : m.dependencias()) if (um(d, true) != Estado.EM_DIA) return Estado.VELHO;
		return e;
	}

	/** Ja baixado e esperando reiniciar tambem conta como em dia. */
	private Estado um(Catalogo.Mod m, boolean dependencia) throws IOException {
		return guardado(m) ? Estado.EM_DIA : Catalogo.estado(mods, m, dependencia);
	}

	private boolean guardado(Catalogo.Mod m) throws IOException {
		return pendente != null && Catalogo.estado(pendente, m, true) == Estado.EM_DIA;
	}

	private void resumir() {
		int emDia = 0, falta = 0, velho = 0;
		for (Catalogo.Mod m : cat.mods) {
			try {
				switch (estado(m, false)) {
					case EM_DIA -> emDia++;
					case FALTA -> falta++;
					case VELHO -> velho++;
				}
			} catch (IOException e) {
				falta++;
			}
		}
		if (ocupados.isEmpty())
			resumo.setText(cat.mods.size() + " mods listados  \u2022  " + emDia + " em dia  \u2022  " + falta
					+ " n\u00e3o instalado(s)  \u2022  " + velho + " para atualizar");
		boolean baixando = !ocupados.isEmpty();
		jogar.setEnabled(!baixando);
		Map<String, Catalogo.Mod> falta2 = obrigatorias();
		jogar.setText(falta2.isEmpty() && temPendente() ? "FECHAR E INSTALAR" : "JOGAR MINECRAFT");
		resumo.setForeground(falta2.isEmpty() ? FRACO : AVISO);
		if (!falta2.isEmpty() && !baixando) {
			resumo.setText("Para o jogo abrir, baixe: "
					+ String.join(" e ", falta2.values().stream().map(Catalogo.Mod::nome).toList()));
			pronto.setText("\u25cf  Falta baixar");
			pronto.setForeground(AVISO);
			return;
		}
		pronto.setText(baixando ? "\u25cf  Baixando..." : "\u25cf  Pronto para jogar");
		pronto.setForeground(baixando ? AVISO : BOM);
	}

	private JPanel cartao(Catalogo.Mod m, boolean dependencia, Color ladrilho) throws Exception {
		Map<String, Catalogo.Mod> exigidas = obrigatorias();
		boolean exigido = dependencia ? exigidas.containsKey(m.id())
				: m.dependencias().stream().anyMatch(d -> exigidas.containsKey(d.id()));
		JPanel c = new Arredondado(CARTAO, LINHA, 14, 1);
		c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
		c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
		fixar(c, CARTAO_L, alturaCartao);
		int largura = CARTAO_L - 28;
		boolean baixo = alturaCartao < 168; // tela baixa: descricao numa linha so

		Estado estado = estado(m, dependencia);
		List<Catalogo.Instalado> tem = Catalogo.instalados(mods, m.id());

		BufferedImage icone = icones.computeIfAbsent(m.id(), id -> {
			BufferedImage i = doJar("/icones/" + id + ".png");
			if (i == null) i = imagem(m.icone());
			return i == null ? null : redondo(i, 42);
		});
		JPanel cabeca = linha();
		cabeca.add(new JLabel(new ImageIcon(icone != null ? icone : ampliar(letras(m.nome(), ladrilho), 42))));
		cabeca.add(Box.createHorizontalStrut(10));
		JPanel nomes = coluna();
		JLabel nome = rotulo(m.nome(), TITULO, 15, TEXTO);
		for (float f = 14.5f; f >= 12 && nome.getPreferredSize().width > largura - 52; f -= 0.5f) nome.setFont(TITULO.deriveFont(f));
		fixar(nome, largura - 52, 19);
		nome.setToolTipText(m.nome());
		por(nomes, nome);
		nomes.add(Box.createVerticalStrut(3));
		boolean marca = exigido || m.obrigatorio();
		por(nomes, etiqueta(marca ? "Obrigat\u00f3rio" : dependencia ? "Depend\u00eancia" : "Opcional",
				marca ? new Color(0xf2a0d8) : dependencia ? new Color(0x4a3a86) : cor,
				!marca && dependencia ? TEXTO : new Color(0x1a1233)));
		cabeca.add(nomes);
		por(c, cabeca);
		c.add(Box.createVerticalStrut(baixo ? 5 : 8));
		JPanel tipo = linha();
		JLabel categoria = rotulo(m.categoria().isEmpty() ? " " : m.categoria(), NORMAL, 12, APAGADO);
		fixar(categoria, largura - (m.mudancas().isEmpty() ? 0 : 82), 15); // comprida demais, termina em ...
		categoria.setToolTipText(m.categoria());
		tipo.add(categoria);
		tipo.add(Box.createHorizontalGlue());
		if (!m.mudancas().isEmpty()) {
			JButton mud = link("O que mudou", 12, cor);
			mud.addActionListener(e -> mudancas(m));
			tipo.add(mud);
		}
		por(c, tipo);
		c.add(Box.createVerticalStrut(3));
		JComponent descricao = texto(m.descricao(), NORMAL, 12, FRACO, largura, baixo ? 1 : 2);
		dica(descricao, m.descricao());
		por(c, descricao);
		c.add(Box.createVerticalGlue());
		long bytes = m.tamanho() + (dependencia ? 0 : faltantes(m).stream().mapToLong(Catalogo.Mod::tamanho).sum());
		String antes = tem.isEmpty() ? "" : tem.get(0).versao();
		String situacao;
		if (estado == Estado.EM_DIA && guardado(m)) {
			situacao = "Baixado: " + m.versao() + " \u2022 entra ao fechar";
		} else if (estado == Estado.EM_DIA) {
			situacao = "Vers\u00e3o instalada: " + m.versao();
		} else if (estado == Estado.FALTA) {
			situacao = "N\u00e3o instalado \u2022 " + tamanho(bytes);
		} else if (antes.equals(m.versao())) {
			boolean soDeps = um(m, dependencia) == Estado.EM_DIA;
			situacao = (soDeps ? "Faltam depend\u00eancias" : "Arquivo diferente") + " \u2022 " + tamanho(soDeps ? bytes - m.tamanho() : bytes);
		} else {
			situacao = antes + " \u2192 " + m.versao() + " \u2022 " + tamanho(bytes);
		}
		JLabel s = rotulo(situacao, FORTE, 12, estado == Estado.EM_DIA ? BOM : estado == Estado.FALTA ? TEXTO : AVISO);
		fixar(s, largura, 16);
		s.setToolTipText(situacao);
		por(c, s);
		c.add(Box.createVerticalStrut(baixo ? 5 : 7));

		JButton b;
		if (ocupados.contains(m.id())) {
			b = botao("Baixando...", Estilo.APAGADO, 12, largura, 30);
			andamentos.put(m.id(), b);
		} else if (estado == Estado.EM_DIA) {
			b = botao(guardado(m) ? "\u2713  Baixado" : "\u2713  Tudo em dia", Estilo.APAGADO, 12, largura, 30);
		} else {
			boolean novo = estado == Estado.FALTA;
			b = botao(exigido && !dependencia ? "BAIXAR O QUE FALTA" : novo ? "BAIXAR" : "ATUALIZAR",
					exigido ? Estilo.VERMELHO : novo ? Estilo.CHEIO : Estilo.CLARO, 13, largura, 30);
			b.addActionListener(e -> instalar(m, dependencia));
		}
		por(c, b);
		return c;
	}

	private List<Catalogo.Mod> faltantes(Catalogo.Mod m) throws IOException {
		List<Catalogo.Mod> l = new ArrayList<>();
		for (Catalogo.Mod d : m.dependencias()) if (um(d, true) != Estado.EM_DIA) l.add(d);
		return l;
	}

	/** Dependencias que faltam de mods ja instalados: sem elas o jogo nao abre. */
	private Map<String, Catalogo.Mod> obrigatorias() {
		Map<String, Catalogo.Mod> l = new LinkedHashMap<>();
		for (Catalogo.Mod m : cat.mods) {
			try {
				if (Catalogo.instalados(mods, m.id()).isEmpty()) continue;
				for (Catalogo.Mod d : m.dependencias()) {
					var tem = Catalogo.instalados(mods, d.id());
					if (!guardado(d) && (tem.isEmpty() || !tem.get(0).versao().equals(d.versao()))) l.put(d.id(), d);
				}
			} catch (IOException e) {
				System.err.println("[Kronalis Updater] " + e);
			}
		}
		return l;
	}

	private void abrirJogo() {
		querJogar = true;
		fechar.run();
	}

	/** Clicou em jogar sem as dependencias: fechar o jogo, ou baixar e rodar. */
	private void perguntar() {
		JDialog d = dialogo("Faltam depend\u00eancias", "As depend\u00eancias do WaterMedia n\u00e3o est\u00e3o instaladas: "
				+ String.join(" e ", obrigatorias().values().stream().map(Catalogo.Mod::nome).toList())
				+ ".\n\nSem elas o jogo n\u00e3o roda.");
		JButton sair = botao("Fechar o jogo", Estilo.APAGADO, 14, 150, 42);
		sair.addActionListener(e -> {
			d.dispose();
			fechar.run();
		});
		JButton ir = botao(pendente == null ? "Baixar e rodar" : "Baixar e fechar", Estilo.VERMELHO, 14, 190, 42);
		ir.addActionListener(e -> {
			d.dispose();
			rodarDepois = true;
			for (Catalogo.Mod m : obrigatorias().values()) instalar(m, true);
		});
		mostrarDialogo(d, sair, ir);
	}

	/** Primeiro as dependencias que faltam, depois o mod. Um download por vez. */
	private void instalar(Catalogo.Mod m, boolean dependencia) {
		if (!ocupados.add(m.id())) return;
		mostrar(secao);
		fila.submit(() -> {
			String erro = null;
			try {
				List<Catalogo.Mod> itens = new ArrayList<>(faltantes(m));
				if (um(m, dependencia) != Estado.EM_DIA) itens.add(m);
				for (Catalogo.Mod item : itens) {
					Catalogo.instalar(pendente == null ? mods : pendente, item, kb -> SwingUtilities.invokeLater(() -> {
						String feito = tamanho(kb * 1024L);
						resumo.setText("Baixando " + item.nome() + ": " + feito
								+ (item.tamanho() > 0 ? " de " + tamanho(item.tamanho()) : ""));
						JButton b = andamentos.get(m.id());
						if (b != null && item.tamanho() > 0) b.setText(Math.min(100, kb * 102400L / item.tamanho()) + "%");
					}));
				}
			} catch (Exception e) {
				erro = e.getMessage();
			}
			String falha = erro;
			SwingUtilities.invokeLater(() -> {
				ocupados.remove(m.id());
				andamentos.remove(m.id());
				mostrar(secao);
				if (falha != null) {
					rodarDepois = false;
					aviso("N\u00e3o deu para instalar " + m.nome(), falha);
				} else if (rodarDepois && ocupados.isEmpty() && obrigatorias().isEmpty()) {
					abrirJogo();
				}
			});
		});
	}

	private void mudancas(Catalogo.Mod m) {
		aviso(m.nome() + " " + m.versao(), "\u2022 " + String.join("\n\u2022 ", m.mudancas()));
	}

	/** Caixa de aviso no mesmo visual da janela. */
	private void aviso(String titulo, String texto) {
		JDialog d = dialogo(titulo, texto);
		JButton ok = botao("Fechar", Estilo.CHEIO, 14, 120, 40);
		ok.addActionListener(e -> d.dispose());
		mostrarDialogo(d, ok);
	}

	private JDialog dialogo(String titulo, String texto) {
		JDialog d = new JDialog(SwingUtilities.getWindowAncestor(raiz), Dialog.ModalityType.APPLICATION_MODAL);
		d.setUndecorated(true);
		Arredondado p = new Arredondado(CARTAO, BORDA, 18, 2);
		p.setLayout(new BorderLayout(0, 14));
		p.setBorder(BorderFactory.createEmptyBorder(22, 26, 20, 26));
		p.add(rotulo(titulo, TITULO, 20, TEXTO), BorderLayout.NORTH);
		JTextArea t = new JTextArea(texto);
		t.setEditable(false);
		t.setFocusable(false);
		t.setLineWrap(true);
		t.setWrapStyleWord(true);
		t.setOpaque(false);
		t.setForeground(FRACO);
		t.setFont(NORMAL.deriveFont(14f));
		JScrollPane s = new JScrollPane(t, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
				JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		s.setBorder(null);
		s.setOpaque(false);
		s.getViewport().setOpaque(false);
		barra(s.getVerticalScrollBar());
		p.add(s, BorderLayout.CENTER);
		d.setContentPane(p);
		return d;
	}

	private void mostrarDialogo(JDialog d, JButton... botoes) {
		JPanel p = (JPanel) d.getContentPane();
		JPanel baixo = linha();
		baixo.add(Box.createHorizontalGlue());
		for (JButton b : botoes) {
			baixo.add(Box.createHorizontalStrut(10));
			baixo.add(b);
		}
		p.add(baixo, BorderLayout.SOUTH);
		d.setSize(460, 280);
		d.setShape(new RoundRectangle2D.Double(0, 0, 460, 280, 36, 36));
		d.setLocationRelativeTo(raiz);
		d.setVisible(true);
	}

	private static String tamanho(long bytes) {
		return bytes < 1_048_576 ? Math.max(1, bytes / 1024) + " KB"
				: String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.1f MB", bytes / 1_048_576.0);
	}

	private static void por(JPanel coluna, JComponent c) {
		c.setAlignmentX(Component.LEFT_ALIGNMENT);
		coluna.add(c);
	}

	/** Texto quebrado em linhas, cortado com reticencias. */
	private JComponent texto(String t, Font base, int tam, Color cor, int largura, int maximo) {
		var medida = new JLabel().getFontMetrics(base.deriveFont((float) tam));
		List<String> linhas = new ArrayList<>();
		String atual = "";
		for (String p : t.split("\\s+")) {
			String teste = atual.isEmpty() ? p : atual + " " + p;
			if (medida.stringWidth(teste) <= largura || atual.isEmpty()) atual = teste;
			else {
				linhas.add(atual);
				atual = p;
			}
		}
		if (!atual.isEmpty()) linhas.add(atual);
		if (linhas.size() > maximo) {
			linhas = new ArrayList<>(linhas.subList(0, maximo));
			linhas.set(maximo - 1, linhas.get(maximo - 1) + "...");
		}
		JPanel p = coluna();
		for (String l : linhas) por(p, rotulo(l, base, tam, cor));
		return p;
	}

	private static JComponent etiqueta(String t, Color fundo, Color frente) {
		JLabel l = new JLabel(t) {
			@Override
			protected void paintComponent(Graphics g0) {
				Graphics2D g = liso(g0);
				g.setColor(fundo);
				g.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
				g.dispose();
				super.paintComponent(g0);
			}
		};
		l.setFont(FORTE.deriveFont(11f));
		l.setForeground(frente);
		l.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
		return l;
	}

	private static void dica(JComponent c, String t) {
		c.setToolTipText(t);
		for (Component f : c.getComponents()) if (f instanceof JComponent j) j.setToolTipText(t);
	}

	private static BufferedImage ampliar(BufferedImage i, int lado) {
		BufferedImage img = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = liso(img.createGraphics());
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(i, 0, 0, lado, lado, null);
		g.dispose();
		return img;
	}

	/** O logo da lista, ou o que vem dentro do jar. */
	private static BufferedImage logo(Catalogo cat) {
		BufferedImage i = imagem(cat.logo);
		return i != null ? i : doJar("/icones/logo.png");
	}

	private static BufferedImage doJar(String caminho) {
		try (InputStream in = Janela.class.getResourceAsStream(caminho)) {
			return in == null ? null : ImageIO.read(in);
		} catch (IOException e) {
			return null;
		}
	}

	// ---------------- pecas ----------------

	/** Painel com cantos redondos e borda. */
	static final class Arredondado extends JPanel {
		private final Color fundo, borda;
		private final int raio, traco;

		Arredondado(Color fundo, Color borda, int raio, int traco) {
			this.fundo = fundo;
			this.borda = borda;
			this.raio = raio;
			this.traco = traco;
			setOpaque(false);
		}

		@Override
		protected void paintComponent(Graphics g0) {
			Graphics2D g = liso(g0);
			g.setColor(borda);
			g.fillRoundRect(0, 0, getWidth(), getHeight(), raio * 2, raio * 2);
			g.setColor(fundo);
			g.fillRoundRect(traco, traco, getWidth() - traco * 2, getHeight() - traco * 2, (raio - traco) * 2,
					(raio - traco) * 2);
			g.dispose();
		}
	}

	private static Graphics2D liso(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		return g2;
	}

	private static void arrastar(JComponent alvo, JFrame janela) {
		MouseAdapter m = new MouseAdapter() {
			private Point de;

			@Override
			public void mousePressed(MouseEvent e) {
				de = e.getPoint();
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				Point p = e.getLocationOnScreen();
				if (de != null) janela.setLocation(p.x - de.x, p.y - de.y);
			}
		};
		alvo.addMouseListener(m);
		alvo.addMouseMotionListener(m);
	}

	private static void barra(JScrollBar b) {
		b.setUnitIncrement(18);
		b.setPreferredSize(new Dimension(8, 0));
		b.setOpaque(false);
		b.setUI(new BasicScrollBarUI() {
			private JButton nada() {
				JButton x = new JButton();
				x.setPreferredSize(new Dimension(0, 0));
				return x;
			}

			@Override
			protected JButton createDecreaseButton(int o) {
				return nada();
			}

			@Override
			protected JButton createIncreaseButton(int o) {
				return nada();
			}

			@Override
			protected void paintTrack(Graphics g, JComponent c, java.awt.Rectangle r) {
			}

			@Override
			protected void paintThumb(Graphics g0, JComponent c, java.awt.Rectangle r) {
				Graphics2D g = liso(g0);
				g.setColor(LINHA);
				g.fillRoundRect(r.x + 2, r.y, r.width - 2, r.height, 6, 6);
				g.dispose();
			}
		});
	}

	private static Font fonte(String arquivo, int estiloReserva) {
		try (InputStream in = Janela.class.getResourceAsStream("/fontes/" + arquivo)) {
			if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in);
		} catch (Exception ignorado) {
			// sem a fonte do jar, usa a do sistema
		}
		return new Font(Font.SANS_SERIF, estiloReserva, 12);
	}

	private static BufferedImage imagem(String url) {
		if (url == null || url.isEmpty()) return null;
		try {
			return ImageIO.read(new ByteArrayInputStream(Catalogo.bytes(url)));
		} catch (Exception e) {
			return null;
		}
	}

	private static Color cor(String hex) {
		try {
			return Color.decode(hex);
		} catch (NumberFormatException e) {
			return new Color(0xb9a8ff);
		}
	}

	private static BufferedImage redondo(BufferedImage origem, int lado) {
		BufferedImage img = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = liso(img.createGraphics());
		g.fillRoundRect(0, 0, lado, lado, 16, 16);
		g.setComposite(java.awt.AlphaComposite.SrcIn);
		g.drawImage(origem.getScaledInstance(lado, lado, java.awt.Image.SCALE_SMOOTH), 0, 0, null);
		g.dispose();
		return img;
	}

	/** Quadradinho com as iniciais, para mod sem icone. */
	private static BufferedImage letras(String nome, Color fundo) {
		BufferedImage img = new BufferedImage(44, 44, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = liso(img.createGraphics());
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(fundo);
		g.fillRoundRect(0, 0, 44, 44, 16, 16);
		g.setColor(TEXTO);
		g.setFont(FORTE.deriveFont(14f));
		String curto = nome.replaceFirst("(?i)^kronalis\\s+", "");
		String t = curto.isEmpty() ? "?" : curto.substring(0, Math.min(2, curto.length())).toUpperCase();
		g.drawString(t, (44 - g.getFontMetrics().stringWidth(t)) / 2, 27);
		g.dispose();
		return img;
	}

	private static JLabel rotulo(String t, Font base, int tamanho, Color cor) {
		JLabel l = new JLabel();
		l.putClientProperty("html.disable", Boolean.TRUE); // texto da internet nunca vira HTML
		l.setText(t);
		l.setFont(base.deriveFont((float) tamanho));
		l.setForeground(cor);
		return l;
	}

	private static JButton link(String texto, int tamanho, Color cor) {
		JButton b = new JButton(texto);
		b.setUI(new BasicButtonUI());
		b.setOpaque(false);
		b.setContentAreaFilled(false);
		b.setFocusPainted(false);
		b.setBorder(BorderFactory.createEmptyBorder());
		b.setFont(NORMAL.deriveFont((float) tamanho));
		b.setForeground(cor);
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		return b;
	}

	enum Estilo {
		CHEIO, CLARO, APAGADO, VERMELHO
	}

	private JButton botao(String texto, Estilo estilo, int tamanho, int largura, int altura) {
		JButton b = new JButton(texto) {
			@Override
			protected void paintComponent(Graphics g0) {
				Graphics2D g = liso(g0);
				if (!isEnabled()) g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.4f));
				g.setColor(estilo == Estilo.VERMELHO ? new Color(0xd93a4c) : estilo == Estilo.CHEIO ? cor : estilo == Estilo.CLARO ? new Color(0xf2a0d8) : new Color(0x2a2150));
				g.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
				g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				g.setColor(estilo == Estilo.VERMELHO ? Color.WHITE : estilo == Estilo.APAGADO ? new Color(0xd8ceff) : new Color(0x1a1233));
				g.setFont(getFont());
				var m = g.getFontMetrics();
				g.drawString(getText(), (getWidth() - m.stringWidth(getText())) / 2,
						(getHeight() - m.getHeight()) / 2 + m.getAscent());
				g.dispose();
			}
		};
		b.setOpaque(false);
		b.setContentAreaFilled(false);
		b.setBorderPainted(false);
		b.setFocusPainted(false);
		b.setFont((tamanho >= 16 ? TITULO : FORTE).deriveFont((float) tamanho));
		if (estilo != Estilo.APAGADO) b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		fixar(b, largura, altura);
		return b;
	}

	private static void fixar(JComponent c, int largura, int altura) {
		Dimension d = new Dimension(largura, altura);
		if (largura != Integer.MAX_VALUE) {
			c.setPreferredSize(d);
			c.setMinimumSize(d);
		} else {
			c.setPreferredSize(new Dimension(0, altura));
		}
		c.setMaximumSize(d);
	}

	private static JPanel linha() {
		JPanel p = new JPanel();
		p.setOpaque(false);
		p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
		return p;
	}

	private static JPanel coluna() {
		JPanel p = new JPanel();
		p.setOpaque(false);
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		return p;
	}
}
