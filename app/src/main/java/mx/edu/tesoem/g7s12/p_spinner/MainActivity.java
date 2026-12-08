package mx.edu.tesoem.g7s12.p_spinner;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Pokédex con Spinner, versión mejorada de la práctica base.
 *
 * MEJORA 1 · Interfaz:  buscador con ícono y botón de borrar, chips de filtro,
 *                       contador de resultados, indicador de carga, ficha como
 *                       BottomSheet de Material 3 con tarjeta de imagen y chips
 *                       de tipo en su color.
 * MEJORA 2 · Filtrado:  la lista se filtra mientras se escribe y con los chips de
 *                       generación y tipo; el Spinner se vuelve a llenar solo con
 *                       las coincidencias (lógica en FiltroPokedex).
 * MEJORA 3 · Caché:     la lista, las fichas y las imágenes se guardan en disco
 *                       (CacheLocal). La app abre al instante con lo guardado y
 *                       solo vuelve a descargar si pasaron 24 h o el usuario toca
 *                       «Actualizar datos»; sin red sigue funcionando con la caché.
 */
public class MainActivity extends AppCompatActivity {

    private WikiDexCliente cliente;
    private CacheLocal cache;
    private PokemonSpinnerAdapter adaptador;
    private Pokemon marcador;

    /** Todos los Pokémon conocidos (de la caché o de la red). */
    private final List<Pokemon> todos = new ArrayList<>();
    /** Los que cumplen los filtros actuales: lo que muestra el Spinner. */
    private List<Pokemon> coincidencias = new ArrayList<>();

    private int generacionElegida = 0;   // 0 = todas
    private String tipoElegido = null;   // null = todos
    private Pokemon fichaEnCurso = null; // el Pokémon cuya ficha está abierta

    private View raiz;
    private MaterialToolbar barra;
    private LinearProgressIndicator progreso;
    private TextInputEditText campoBusqueda;
    private ChipGroup chipsGeneracion;
    private ChipGroup chipsTipo;
    private TextView textoResultados;
    private TextView textoEstado;
    private Spinner spinner;
    private MaterialButton botonBuscar;

    // ================================================================== Ciclo de vida
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        raiz = findViewById(R.id.main);
        barra = findViewById(R.id.barra);
        progreso = findViewById(R.id.progreso);
        campoBusqueda = findViewById(R.id.campoBusqueda);
        chipsGeneracion = findViewById(R.id.chipsGeneracion);
        chipsTipo = findViewById(R.id.chipsTipo);
        textoResultados = findViewById(R.id.textoResultados);
        textoEstado = findViewById(R.id.textoEstado);
        spinner = findViewById(R.id.spinnerPokedex);
        botonBuscar = findViewById(R.id.botonBuscar);

        cliente = new WikiDexCliente();
        cache = new CacheLocal(this);

        configurarInsets();
        configurarBarra();
        configurarFiltros();
        configurarBuscador();
        configurarSpinner();

        cargarLista(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cliente.cerrar();
    }

    // ================================================================== Configuración
    /** Con edge-to-edge la app dibuja bajo las barras del sistema: se deja el margen. */
    private void configurarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(raiz, (vista, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            vista.setPadding(b.left, b.top, b.right, b.bottom);
            return insets;
        });
    }

    private void configurarBarra() {
        barra.inflateMenu(R.menu.menu_pokedex);
        barra.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.accion_recargar) {
                cargarLista(true);
                return true;
            }
            if (id == R.id.accion_borrar_cache) {
                enFondo(() -> {
                    cache.limpiar();
                    return Boolean.TRUE;
                }, ok -> Snackbar.make(raiz, R.string.m_cache_borrada,
                        Snackbar.LENGTH_SHORT).show(), e -> { });
                return true;
            }
            return false;
        });
    }

    /** Crea los chips de generación y de tipo y registra sus listeners. */
    private void configurarFiltros() {
        List<String> etiquetasGen = new ArrayList<>();
        List<Object> valoresGen = new ArrayList<>();
        etiquetasGen.add(getString(R.string.m_todas));
        valoresGen.add(0);
        for (int g = 1; g <= FiltroPokedex.FIN_GENERACION.length; g++) {
            etiquetasGen.add(getString(R.string.m_generacion, g));
            valoresGen.add(g);
        }
        crearChips(chipsGeneracion, etiquetasGen, valoresGen);

        List<String> etiquetasTipo = new ArrayList<>();
        List<Object> valoresTipo = new ArrayList<>();
        etiquetasTipo.add(getString(R.string.m_todos));
        valoresTipo.add("");
        for (String tipo : FiltroPokedex.TIPOS) {
            etiquetasTipo.add(tipo);
            valoresTipo.add(tipo);
        }
        crearChips(chipsTipo, etiquetasTipo, valoresTipo);

        // Los listeners se registran DESPUÉS de marcar el primer chip de cada grupo
        chipsGeneracion.setOnCheckedStateChangeListener((grupo, ids) -> {
            generacionElegida = ids.isEmpty() ? 0
                    : (Integer) grupo.findViewById(ids.get(0)).getTag();
            aplicarFiltros();
        });
        chipsTipo.setOnCheckedStateChangeListener((grupo, ids) -> {
            String tipo = ids.isEmpty() ? ""
                    : (String) grupo.findViewById(ids.get(0)).getTag();
            tipoElegido = tipo.isEmpty() ? null : tipo;
            aplicarFiltros();
        });
    }

    private void crearChips(ChipGroup grupo, List<String> etiquetas, List<Object> valores) {
        for (int i = 0; i < etiquetas.size(); i++) {
            Chip chip = (Chip) getLayoutInflater()
                    .inflate(R.layout.item_chip_filtro, grupo, false);
            chip.setId(View.generateViewId());
            chip.setText(etiquetas.get(i));
            chip.setTag(valores.get(i));
            grupo.addView(chip);
            if (i == 0) {
                chip.setChecked(true);
            }
        }
    }

    private void configurarBuscador() {
        campoBusqueda.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int inicio, int cuenta, int despues) {
            }

            @Override
            public void onTextChanged(CharSequence s, int inicio, int antes, int cuenta) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                aplicarFiltros(); // filtra mientras se escribe
            }
        });
        campoBusqueda.setOnEditorActionListener((vista, accion, evento) -> {
            if (accion == EditorInfo.IME_ACTION_SEARCH) {
                buscar();
                return true;
            }
            return false;
        });
        botonBuscar.setOnClickListener(v -> buscar());
    }

    private void configurarSpinner() {
        marcador = Pokemon.marcador(getString(R.string.m_selecciona));
        List<Pokemon> elementos = new ArrayList<>();
        elementos.add(marcador); // posición 0: el adaptador la deshabilita en la lista
        adaptador = new PokemonSpinnerAdapter(this, elementos);
        spinner.setAdapter(adaptador);
        spinner.setEnabled(false); // se habilita cuando hay Pokémon que elegir
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> padre, View vista, int posicion, long id) {
                Pokemon elegido = adaptador.getItem(posicion);
                // Se ignora el marcador (el Spinner lo selecciona solo al llenarse
                // y al cerrar la ficha) y el Pokémon cuya ficha ya está abierta.
                if (elegido == null || elegido.esMarcador() || elegido == fichaEnCurso) {
                    return;
                }
                mostrarFicha(elegido);
            }

            @Override
            public void onNothingSelected(AdapterView<?> padre) {
            }
        });
        actualizarContador();
    }

    // ================================================================== Filtrado (mejora 2)
    private void aplicarFiltros() {
        String texto = campoBusqueda.getText() == null ? ""
                : campoBusqueda.getText().toString();
        coincidencias = FiltroPokedex.filtrar(todos, texto, generacionElegida, tipoElegido);

        // Se vuelve a llenar el Spinner: marcador + coincidencias
        adaptador.setNotifyOnChange(false);
        adaptador.clear();
        adaptador.add(marcador);
        adaptador.addAll(coincidencias);
        adaptador.notifyDataSetChanged();
        spinner.setSelection(0);
        actualizarContador();
    }

    private void actualizarContador() {
        if (todos.isEmpty()) {
            textoResultados.setText("");
            spinner.setEnabled(false);
            return;
        }
        if (coincidencias.isEmpty()) {
            textoResultados.setText(R.string.m_sin_resultados);
        } else {
            textoResultados.setText(getString(R.string.m_formato_resultados,
                    coincidencias.size(), todos.size()));
        }
        spinner.setEnabled(!coincidencias.isEmpty());
    }

    /** Botón «Buscar» o tecla de búsqueda: abre la ficha de la mejor coincidencia. */
    private void buscar() {
        WindowCompat.getInsetsController(getWindow(), raiz)
                .hide(WindowInsetsCompat.Type.ime());
        if (todos.isEmpty()) {
            Snackbar.make(raiz, R.string.m_estado_error, Snackbar.LENGTH_SHORT).show();
            return;
        }
        String texto = campoBusqueda.getText() == null ? ""
                : campoBusqueda.getText().toString();
        Pokemon elegido = FiltroPokedex.mejorCoincidencia(coincidencias, texto);
        if (elegido == null) {
            Snackbar.make(raiz, R.string.m_sin_resultados, Snackbar.LENGTH_SHORT).show();
            return;
        }
        // Se marca primero la ficha en curso para que el listener del Spinner no la abra dos veces
        spinner.setSelection(coincidencias.indexOf(elegido) + 1);
        mostrarFicha(elegido);
    }

    // ================================================================== Lista y caché (mejora 3)
    /**
     * Estrategia «caché primero»:
     *  1. Si hay lista guardada, se muestra de inmediato.
     *  2. Si no hay, o tiene más de 24 h, o el usuario pidió actualizar (forzar),
     *     se descarga de WikiDex y se vuelve a guardar.
     *  3. Si la descarga falla y había datos, la app sigue con ellos.
     */
    private void cargarLista(boolean forzar) {
        mostrarCargando(true);
        enFondo(() -> cache.leerLista(),
                guardada -> {
                    boolean hayCache = guardada != null;
                    if (hayCache && todos.isEmpty()) {
                        aplicarLista(guardada.dato);
                    }
                    boolean vencida = !hayCache || guardada.edadMs > CacheLocal.TTL_LISTA_MS;
                    if (forzar || vencida) {
                        descargarLista();
                    } else {
                        mostrarCargando(false);
                        textoEstado.setText(getString(R.string.m_estado_cache,
                                textoEdad(guardada.edadMs)));
                    }
                },
                error -> descargarLista());
    }

    private void descargarLista() {
        cliente.obtenerPokedex(WikiDexCliente.Respuesta.de(
                lista -> {
                    int antes = todos.size();
                    enFondo(() -> {
                        cache.guardarLista(lista);
                        return Boolean.TRUE;
                    }, ok -> { }, e -> { });
                    aplicarLista(lista);
                    mostrarCargando(false);
                    textoEstado.setText(R.string.m_estado_actualizado);
                    if (antes > 0 && lista.size() > antes) {
                        Snackbar.make(raiz, getString(R.string.m_nuevos, lista.size() - antes),
                                Snackbar.LENGTH_LONG).show();
                    }
                },
                causa -> {
                    mostrarCargando(false);
                    if (!todos.isEmpty()) {
                        textoEstado.setText(R.string.m_estado_sin_conexion);
                        Snackbar.make(raiz, R.string.m_estado_sin_conexion,
                                Snackbar.LENGTH_LONG).show();
                    } else {
                        textoEstado.setText(R.string.m_estado_error);
                        Snackbar.make(raiz, R.string.m_estado_error, Snackbar.LENGTH_INDEFINITE)
                                .setAction(R.string.m_reintentar, v -> cargarLista(true))
                                .show();
                    }
                }));
    }

    private void aplicarLista(List<Pokemon> lista) {
        todos.clear();
        todos.addAll(lista);
        aplicarFiltros();
    }

    private void mostrarCargando(boolean cargando) {
        progreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
        barra.getMenu().findItem(R.id.accion_recargar).setEnabled(!cargando);
    }

    // ================================================================== Ficha (mejora 1)
    /** Vistas de la ficha abierta, agrupadas para pasarlas a los callbacks. */
    private static final class Ficha {
        final BottomSheetDialog dialogo;
        final TextView descripcion;
        final TextView origen;
        final ImageView imagen;
        final View progresoImagen;
        final MaterialButton verWiki;

        Ficha(BottomSheetDialog dialogo, View vista) {
            this.dialogo = dialogo;
            descripcion = vista.findViewById(R.id.textoDescripcion);
            origen = vista.findViewById(R.id.textoOrigenDatos);
            imagen = vista.findViewById(R.id.imagenFicha);
            progresoImagen = vista.findViewById(R.id.progresoImagen);
            verWiki = vista.findViewById(R.id.botonVerWiki);
        }
    }

    private void mostrarFicha(Pokemon pokemon) {
        if (fichaEnCurso == pokemon) {
            return;
        }
        fichaEnCurso = pokemon;

        View vista = getLayoutInflater().inflate(R.layout.ficha_pokemon, null);
        BottomSheetDialog dialogo = new BottomSheetDialog(this);
        dialogo.setContentView(vista);
        dialogo.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialogo.getBehavior().setSkipCollapsed(true);
        // Al cerrar la ficha el Spinner vuelve al marcador: así se puede volver
        // a elegir el mismo Pokémon (el Spinner no avisa si no cambia de posición)
        dialogo.setOnDismissListener(d -> {
            if (fichaEnCurso == pokemon) {
                fichaEnCurso = null;
            }
            spinner.setSelection(0);
        });

        Ficha ficha = new Ficha(dialogo, vista);
        ((TextView) vista.findViewById(R.id.textoNumeroFicha))
                .setText(pokemon.getNumeroFormateado());
        ((TextView) vista.findViewById(R.id.textoNombreFicha)).setText(pokemon.getNombre());
        ChipGroup tipos = vista.findViewById(R.id.chipsTiposFicha);
        for (String tipo : pokemon.getTipos()) {
            tipos.addView(crearChipTipo(tipos, tipo));
        }
        vista.findViewById(R.id.botonCerrarFicha).setOnClickListener(v -> dialogo.dismiss());
        ficha.verWiki.setEnabled(false);
        ficha.descripcion.setText(R.string.m_ficha_cargando);
        ponerImagen(ficha, null);
        ficha.progresoImagen.setVisibility(View.VISIBLE);

        dialogo.show();
        cargarDetalle(pokemon, ficha);
    }

    private Chip crearChipTipo(ChipGroup grupo, String tipo) {
        Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_chip_tipo, grupo, false);
        int fondo = TipoColores.colorDe(tipo);
        chip.setText(tipo);
        chip.setChipBackgroundColor(ColorStateList.valueOf(fondo));
        chip.setTextColor(TipoColores.colorTextoSobre(fondo));
        return chip;
    }

    /** Ficha: primero la caché; solo se consulta WikiDex si falta o pasaron 7 días. */
    private void cargarDetalle(Pokemon pokemon, Ficha ficha) {
        enFondo(() -> cache.leerDetalle(pokemon.getNombre()),
                guardado -> {
                    if (!ficha.dialogo.isShowing()) {
                        return;
                    }
                    if (guardado != null) {
                        pintarDetalle(ficha, guardado.dato,
                                getString(R.string.m_ficha_origen_cache,
                                        textoEdad(guardado.edadMs)));
                        if (guardado.edadMs > CacheLocal.TTL_DETALLE_MS) {
                            descargarDetalle(pokemon, ficha, true); // se renueva en segundo plano
                        }
                    } else {
                        descargarDetalle(pokemon, ficha, false);
                    }
                },
                error -> descargarDetalle(pokemon, ficha, false));
    }

    private void descargarDetalle(Pokemon pokemon, Ficha ficha, boolean teniaCache) {
        cliente.obtenerDetalle(pokemon.getNombre(), WikiDexCliente.Respuesta.de(
                detalle -> {
                    enFondo(() -> {
                        cache.guardarDetalle(pokemon.getNombre(), detalle);
                        return Boolean.TRUE;
                    }, ok -> { }, e -> { });
                    if (ficha.dialogo.isShowing()) {
                        pintarDetalle(ficha, detalle, getString(R.string.m_ficha_origen_red));
                    }
                },
                causa -> {
                    if (ficha.dialogo.isShowing() && !teniaCache) {
                        ficha.descripcion.setText(R.string.m_ficha_error);
                        ficha.progresoImagen.setVisibility(View.GONE);
                    }
                }));
    }

    private void pintarDetalle(Ficha ficha, DetallePokemon detalle, String origen) {
        ficha.descripcion.setText(detalle.getDescripcion().isEmpty()
                ? getString(R.string.m_ficha_sin_descripcion) : detalle.getDescripcion());
        ficha.origen.setText(origen);
        ficha.verWiki.setEnabled(true);
        ficha.verWiki.setOnClickListener(v -> abrirNavegador(detalle.getUrlPagina()));
        cargarImagen(ficha, detalle.getUrlImagen());
    }

    // ------------------------------------------------------------------ Imagen
    private void cargarImagen(Ficha ficha, String url) {
        if (url == null) {
            ponerImagen(ficha, null);
            return;
        }
        ficha.progresoImagen.setVisibility(View.VISIBLE);
        enFondo(() -> cache.leerImagen(url),
                imagen -> {
                    if (imagen != null) {
                        ponerImagen(ficha, imagen);
                    } else {
                        descargarImagen(ficha, url);
                    }
                },
                error -> descargarImagen(ficha, url));
    }

    private void descargarImagen(Ficha ficha, String url) {
        cliente.descargarImagen(url, WikiDexCliente.Respuesta.de(
                imagen -> {
                    enFondo(() -> {
                        cache.guardarImagen(url, imagen);
                        return Boolean.TRUE;
                    }, ok -> { }, e -> { });
                    ponerImagen(ficha, imagen);
                },
                causa -> ponerImagen(ficha, null)));
    }

    /** bitmap null = sin imagen: se muestra el ícono genérico y se oculta el progreso. */
    private void ponerImagen(Ficha ficha, Bitmap bitmap) {
        if (!ficha.dialogo.isShowing() && bitmap != null) {
            return;
        }
        if (bitmap != null) {
            ficha.progresoImagen.setVisibility(View.GONE);
            ficha.imagen.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ficha.imagen.setImageBitmap(bitmap);
        } else {
            ficha.imagen.setScaleType(ImageView.ScaleType.CENTER);
            ficha.imagen.setImageResource(R.drawable.ic_image);
        }
    }

    private void abrirNavegador(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException sinNavegador) {
            Toast.makeText(this, R.string.m_sin_navegador, Toast.LENGTH_SHORT).show();
        }
    }

    // ================================================================== Utilidades
    /**
     * Ejecuta un trabajo en un hilo de fondo (lectura o escritura de la caché) y
     * entrega el resultado en el hilo principal.
     */
    private <T> void enFondo(WikiDexCliente.Tarea<T> tarea,
                             Consumer<T> alExito, Consumer<Exception> alError) {
        cliente.ejecutar(tarea, WikiDexCliente.Respuesta.de(alExito, alError));
    }

    /** «hace un momento», «hace 5 min», «hace 3 h», «hace 2 d». */
    private String textoEdad(long edadMs) {
        long minutos = edadMs / 60_000;
        if (minutos < 1) {
            return getString(R.string.m_hace_momento);
        }
        if (minutos < 60) {
            return getString(R.string.m_hace_min, (int) minutos);
        }
        long horas = minutos / 60;
        if (horas < 24) {
            return getString(R.string.m_hace_horas, (int) horas);
        }
        return getString(R.string.m_hace_dias, (int) (horas / 24));
    }
}
