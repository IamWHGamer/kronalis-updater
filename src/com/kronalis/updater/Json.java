package com.kronalis.updater;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Leitor de JSON pequeno, para o jar nao precisar de biblioteca nenhuma. */
final class Json {
	private final String s;
	private int i;

	private Json(String s) {
		this.s = s;
	}

	static Object ler(String texto) {
		Json j = new Json(texto.startsWith("\uFEFF") ? texto.substring(1) : texto);
		Object v = j.valor();
		j.espaco();
		if (j.i != j.s.length()) throw new IllegalArgumentException("JSON com sobra na posicao " + j.i);
		return v;
	}

	private void espaco() {
		while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
	}

	private char olha() {
		espaco();
		if (i >= s.length()) throw new IllegalArgumentException("JSON incompleto");
		return s.charAt(i);
	}

	private void exige(char c) {
		if (olha() != c) throw new IllegalArgumentException("JSON: esperava " + c + " na posicao " + i);
		i++;
	}

	private Object valor() {
		char c = olha();
		if (c == '{') {
			i++;
			Map<String, Object> m = new LinkedHashMap<>();
			while (olha() != '}') {
				String k = texto();
				exige(':');
				m.put(k, valor());
				if (olha() != '}') exige(',');
			}
			i++;
			return m;
		}
		if (c == '[') {
			i++;
			List<Object> l = new ArrayList<>();
			while (olha() != ']') {
				l.add(valor());
				if (olha() != ']') exige(',');
			}
			i++;
			return l;
		}
		if (c == '"') return texto();
		int ini = i;
		while (i < s.length() && ",}] \r\n\t".indexOf(s.charAt(i)) < 0) i++;
		String p = s.substring(ini, i);
		if (p.equals("true")) return Boolean.TRUE;
		if (p.equals("false")) return Boolean.FALSE;
		if (p.equals("null")) return null;
		return Double.valueOf(p);
	}

	private String texto() {
		exige('"');
		StringBuilder b = new StringBuilder();
		while (true) {
			char c = s.charAt(i++);
			if (c == '"') return b.toString();
			if (c != '\\') {
				b.append(c);
				continue;
			}
			char e = s.charAt(i++);
			switch (e) {
				case 'n' -> b.append('\n');
				case 't' -> b.append('\t');
				case 'r' -> b.append('\r');
				case 'b' -> b.append('\b');
				case 'f' -> b.append('\f');
				case 'u' -> {
					b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
					i += 4;
				}
				default -> b.append(e);
			}
		}
	}
}
