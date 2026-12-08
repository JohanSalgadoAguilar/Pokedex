package mx.edu.tesoem.g7s12.p_spinner;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * MEJORA 2 · Filtrado de las búsquedas.
 *
 * Lógica pura de Java (sin Android) que decide qué Pokémon llenan el Spinner
 * según tres criterios que se combinan: texto escrito, generación y tipo.
 * Al no depender de Android se puede probar con una prueba unitaria normal.
 */
public final class FiltroPokedex {

    /** Último número nacional de cada generación (índice 0 = generación 1). */
    public static final int[] FIN_GENERACION =
            {151, 251, 386, 493, 649, 721, 809, 905, 1025};

    /** Tipos tal como los escribe WikiDex, para crear los chips de filtro. */
    public static final String[] TIPOS = {
            "Acero", "Agua", "Bicho", "Dragón", "Eléctrico", "Fantasma", "Fuego",
            "Hada", "Hielo", "Lucha", "Normal", "Planta", "Psíquico", "Roca",
            "Siniestro", "Tierra", "Veneno", "Volador"};

    private FiltroPokedex() {
    }

    /** Generación (1 a 9) a la que pertenece un número nacional; 0 si no existe. */
    public static int generacionDe(int numero) {
        if (numero < 1) {
            return 0;
        }
        for (int i = 0; i < FIN_GENERACION.length; i++) {
            if (numero <= FIN_GENERACION[i]) {
                return i + 1;
            }
        }
        return FIN_GENERACION.length; // números nuevos: se agrupan en la última
    }

    /** Minúsculas y sin acentos: «Pikachú», «PIKACHU» y «pikachu» son iguales. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT).trim();
    }

    /**
     * @param texto      nombre (completo o parte), número («25», «#0025») o vacío
     * @param generacion 0 = todas, 1 a 9 = solo esa generación
     * @param tipo       null = todos, o un tipo como «Fuego»
     */
    public static List<Pokemon> filtrar(List<Pokemon> todos, String texto,
                                        int generacion, String tipo) {
        String buscado = normalizar(texto);
        if (buscado.startsWith("#")) {
            buscado = buscado.substring(1);
        }
        boolean esNumero = !buscado.isEmpty() && buscado.chars().allMatch(Character::isDigit);
        String tipoNormal = tipo == null ? null : normalizar(tipo);

        List<Pokemon> resultado = new ArrayList<>();
        for (Pokemon p : todos) {
            if (p.esMarcador()) {
                continue;
            }
            if (generacion > 0 && generacionDe(p.getNumero()) != generacion) {
                continue;
            }
            if (tipoNormal != null && !tieneTipo(p, tipoNormal)) {
                continue;
            }
            if (!buscado.isEmpty()) {
                boolean coincide = esNumero
                        ? p.getNumeroFormateado().substring(1).contains(buscado)
                        : normalizar(p.getNombre()).contains(buscado);
                if (!coincide) {
                    continue;
                }
            }
            resultado.add(p);
        }
        return resultado;
    }

    /**
     * Elige a cuál abrir al pulsar «Buscar»: el que coincide exactamente con el
     * nombre o el número escrito (así «Mew» abre a Mew y no a Mewtwo); si no hay
     * coincidencia exacta, el primero de la lista. null si la lista está vacía.
     */
    public static Pokemon mejorCoincidencia(List<Pokemon> coincidencias, String texto) {
        if (coincidencias.isEmpty()) {
            return null;
        }
        String buscado = normalizar(texto);
        if (buscado.startsWith("#")) {
            buscado = buscado.substring(1);
        }
        for (Pokemon p : coincidencias) {
            boolean exacto = normalizar(p.getNombre()).equals(buscado)
                    || (!buscado.isEmpty() && buscado.length() <= 6
                    && buscado.chars().allMatch(Character::isDigit)
                    && p.getNumero() == Integer.parseInt(buscado));
            if (exacto) {
                return p;
            }
        }
        return coincidencias.get(0);
    }

    private static boolean tieneTipo(Pokemon p, String tipoNormal) {
        for (String t : p.getTipos()) {
            if (normalizar(t).equals(tipoNormal)) {
                return true;
            }
        }
        return false;
    }
}
