package mx.edu.tesoem.g7s12.p_spinner;

/**
 * MEJORA 1 · Interfaz: color propio de cada tipo Pokémon para los chips de la ficha.
 * Son colores de identidad del dominio (como los de un semáforo): no cambian
 * con Material You, pero el color del texto se elige por contraste.
 */
public final class TipoColores {

    private TipoColores() {
    }

    public static int colorDe(String tipo) {
        switch (FiltroPokedex.normalizar(tipo)) {
            case "acero":      return 0xFF60A1B8;
            case "agua":       return 0xFF4592C4;
            case "bicho":      return 0xFF92BC2C;
            case "dragon":     return 0xFF0C69C8;
            case "electrico":  return 0xFFEED535;
            case "fantasma":   return 0xFF5F6DBC;
            case "fuego":      return 0xFFFBA54C;
            case "hada":       return 0xFFEE90E6;
            case "hielo":      return 0xFF75D0C1;
            case "lucha":      return 0xFFD3425F;
            case "planta":     return 0xFF5FBD58;
            case "psiquico":   return 0xFFFA8581;
            case "roca":       return 0xFFC9BB8A;
            case "siniestro":  return 0xFF595761;
            case "tierra":     return 0xFFDA7C4D;
            case "veneno":     return 0xFFB763CF;
            case "volador":    return 0xFFA1BBEC;
            default:           return 0xFFA0A29F; // Normal y desconocidos
        }
    }

    /** Negro o blanco, el que más contraste dé sobre el color de fondo (luminancia WCAG). */
    public static int colorTextoSobre(int fondo) {
        double r = canal((fondo >> 16) & 0xFF);
        double g = canal((fondo >> 8) & 0xFF);
        double b = canal(fondo & 0xFF);
        double luminancia = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return luminancia > 0.35 ? 0xFF1B1B1B : 0xFFFFFFFF;
    }

    private static double canal(int valor) {
        double c = valor / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
