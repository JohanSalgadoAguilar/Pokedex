package mx.edu.tesoem.g7s12.p_spinner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pruebas de la mejora 2: el filtro que llena el Spinner. */
public class FiltroPokedexTest {

    private static List<Pokemon> muestra() {
        List<Pokemon> l = new ArrayList<>();
        l.add(new Pokemon(1, "Bulbasaur", Arrays.asList("Planta", "Veneno")));
        l.add(new Pokemon(4, "Charmander", Collections.singletonList("Fuego")));
        l.add(new Pokemon(25, "Pikachu", Collections.singletonList("Eléctrico")));
        l.add(new Pokemon(26, "Raichu", Collections.singletonList("Eléctrico")));
        l.add(new Pokemon(152, "Chikorita", Collections.singletonList("Planta")));
        l.add(new Pokemon(250, "Ho-Oh", Arrays.asList("Fuego", "Volador")));
        l.add(new Pokemon(1025, "Pecharunt", Arrays.asList("Veneno", "Fantasma")));
        return l;
    }

    @Test
    public void sinCriteriosDevuelveTodos() {
        assertEquals(7, FiltroPokedex.filtrar(muestra(), "", 0, null).size());
    }

    @Test
    public void nombreParcialSinAcentosNiMayusculas() {
        assertEquals(1, FiltroPokedex.filtrar(muestra(), "PIKA", 0, null).size());
        assertEquals(2, FiltroPokedex.filtrar(muestra(), "chu", 0, null).size()); // Pikachu, Raichu
    }

    @Test
    public void tipoConAcentoSeEncuentraSinEl() {
        List<Pokemon> r = FiltroPokedex.filtrar(muestra(), "", 0, "Electrico");
        assertEquals(2, r.size());
        assertEquals("Pikachu", r.get(0).getNombre());
    }

    @Test
    public void numeroConOSinAlmohadilla() {
        assertEquals("Pikachu", FiltroPokedex.filtrar(muestra(), "#0025", 0, null).get(0).getNombre());
        assertEquals("Pikachu", FiltroPokedex.filtrar(muestra(), "25", 0, null).get(0).getNombre());
    }

    @Test
    public void generacionesPorRango() {
        assertEquals(1, FiltroPokedex.generacionDe(151));
        assertEquals(2, FiltroPokedex.generacionDe(152));
        assertEquals(2, FiltroPokedex.generacionDe(250));
        assertEquals(9, FiltroPokedex.generacionDe(1025));
        assertEquals(0, FiltroPokedex.generacionDe(0));
        assertEquals(2, FiltroPokedex.filtrar(muestra(), "", 2, null).size()); // Chikorita, Ho-Oh
    }

    @Test
    public void criteriosSeCombinan() {
        List<Pokemon> r = FiltroPokedex.filtrar(muestra(), "", 1, "Planta");
        assertEquals(1, r.size());
        assertEquals("Bulbasaur", r.get(0).getNombre());
        assertTrue(FiltroPokedex.filtrar(muestra(), "pika", 2, null).isEmpty());
    }

    @Test
    public void elMarcadorNuncaEntraEnLosResultados() {
        List<Pokemon> l = muestra();
        l.add(0, Pokemon.marcador("Selecciona"));
        assertEquals(7, FiltroPokedex.filtrar(l, "", 0, null).size());
    }

    @Test
    public void mejorCoincidenciaPrefiereLaExacta() {
        List<Pokemon> l = new ArrayList<>();
        l.add(new Pokemon(150, "Mewtwo", Collections.singletonList("Psíquico")));
        l.add(new Pokemon(151, "Mew", Collections.singletonList("Psíquico")));
        List<Pokemon> r = FiltroPokedex.filtrar(l, "mew", 0, null);
        assertEquals("Mew", FiltroPokedex.mejorCoincidencia(r, "mew").getNombre());
        assertEquals("Mewtwo", FiltroPokedex.mejorCoincidencia(r, "me").getNombre());
        assertEquals("Mew", FiltroPokedex.mejorCoincidencia(r, "#151").getNombre());
        assertEquals("Mewtwo", FiltroPokedex.mejorCoincidencia(r, "99999999999").getNombre());
        assertTrue(FiltroPokedex.mejorCoincidencia(new ArrayList<Pokemon>(), "x") == null);
    }

    @Test
    public void colorDeTextoTieneContraste() {
        assertEquals(0xFF1B1B1B, TipoColores.colorTextoSobre(TipoColores.colorDe("Eléctrico")));
        assertEquals(0xFFFFFFFF, TipoColores.colorTextoSobre(TipoColores.colorDe("Siniestro")));
    }
}
