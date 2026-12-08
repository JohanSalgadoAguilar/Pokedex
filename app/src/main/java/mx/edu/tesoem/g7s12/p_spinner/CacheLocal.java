package mx.edu.tesoem.g7s12.p_spinner;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * MEJORA 3 · Caché y actualización de los datos obtenidos del servidor.
 *
 * Guarda en el almacenamiento de caché de la app (getCacheDir(), que Android
 * puede vaciar si falta espacio) tres cosas:
 *   - la lista de Pokémon (un JSON de ~100 KB, caduca a las 24 h),
 *   - la ficha de cada Pokémon consultado (JSON, caduca a los 7 días),
 *   - las imágenes (PNG en disco + LruCache en memoria, máximo 150 en disco).
 *
 * La antigüedad de cada dato se toma de la fecha de modificación del archivo,
 * por eso no hace falta guardar fechas dentro del JSON.
 *
 * Los métodos leen y escriben archivos: se deben llamar desde un hilo de fondo
 * (WikiDexCliente.ejecutar), nunca desde el hilo principal.
 */
public class CacheLocal {

    public static final long TTL_LISTA_MS = 24L * 60 * 60 * 1000;
    public static final long TTL_DETALLE_MS = 7L * 24 * 60 * 60 * 1000;
    private static final int MAX_IMAGENES_EN_DISCO = 150;

    private static final String ARCHIVO_LISTA = "pokedex_lista.json";

    /** Un dato leído de la caché junto con su antigüedad. */
    public static class Entrada<T> {
        public final T dato;
        public final long edadMs;

        Entrada(T dato, long edadMs) {
            this.dato = dato;
            this.edadMs = edadMs;
        }
    }

    private final File carpeta;
    private final LruCache<String, Bitmap> memoria;

    public CacheLocal(Context contexto) {
        carpeta = new File(contexto.getCacheDir(), "pokedex");
        //noinspection ResultOfMethodCallIgnored
        carpeta.mkdirs();
        // Un octavo de la memoria disponible, medido en KB
        int kb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8);
        memoria = new LruCache<String, Bitmap>(kb) {
            @Override
            protected int sizeOf(String clave, Bitmap imagen) {
                return imagen.getByteCount() / 1024;
            }
        };
    }

    // ------------------------------------------------------------------ Lista
    /** null si no hay lista guardada o el archivo está dañado. */
    public Entrada<List<Pokemon>> leerLista() {
        File archivo = new File(carpeta, ARCHIVO_LISTA);
        if (!archivo.exists()) {
            return null;
        }
        try {
            JSONArray arreglo = new JSONArray(leerTexto(archivo));
            List<Pokemon> lista = new ArrayList<>(arreglo.length());
            for (int i = 0; i < arreglo.length(); i++) {
                JSONObject o = arreglo.getJSONObject(i);
                JSONArray t = o.getJSONArray("t");
                List<String> tipos = new ArrayList<>();
                for (int j = 0; j < t.length(); j++) {
                    tipos.add(t.getString(j));
                }
                lista.add(new Pokemon(o.getInt("n"), o.getString("m"), tipos));
            }
            if (lista.isEmpty()) {
                return null;
            }
            return new Entrada<>(lista, edad(archivo));
        } catch (Exception archivoDanado) {
            //noinspection ResultOfMethodCallIgnored
            archivo.delete(); // un JSON dañado no debe bloquear la app
            return null;
        }
    }

    public void guardarLista(List<Pokemon> lista) throws Exception {
        JSONArray arreglo = new JSONArray();
        for (Pokemon p : lista) {
            JSONObject o = new JSONObject();
            o.put("n", p.getNumero());
            o.put("m", p.getNombre());
            o.put("t", new JSONArray(p.getTipos()));
            arreglo.put(o);
        }
        escribirTexto(new File(carpeta, ARCHIVO_LISTA), arreglo.toString());
    }

    // ------------------------------------------------------------------ Ficha
    public Entrada<DetallePokemon> leerDetalle(String titulo) {
        File archivo = new File(carpeta, "det_" + clave(titulo) + ".json");
        if (!archivo.exists()) {
            return null;
        }
        try {
            JSONObject o = new JSONObject(leerTexto(archivo));
            DetallePokemon detalle = new DetallePokemon(
                    o.getString("titulo"),
                    o.optString("descripcion", ""),
                    o.isNull("urlImagen") ? null : o.getString("urlImagen"),
                    o.optString("urlPagina", "https://www.wikidex.net/"));
            return new Entrada<>(detalle, edad(archivo));
        } catch (Exception archivoDanado) {
            //noinspection ResultOfMethodCallIgnored
            archivo.delete();
            return null;
        }
    }

    public void guardarDetalle(String titulo, DetallePokemon d) throws Exception {
        JSONObject o = new JSONObject();
        o.put("titulo", d.getTitulo());
        o.put("descripcion", d.getDescripcion());
        if (d.getUrlImagen() != null) {
            o.put("urlImagen", d.getUrlImagen());
        }
        o.put("urlPagina", d.getUrlPagina());
        escribirTexto(new File(carpeta, "det_" + clave(titulo) + ".json"), o.toString());
    }

    // ------------------------------------------------------------------ Imágenes
    /** Busca primero en memoria y luego en disco; null si no está en ninguna. */
    public Bitmap leerImagen(String url) {
        Bitmap enMemoria = memoria.get(url);
        if (enMemoria != null) {
            return enMemoria;
        }
        File archivo = new File(carpeta, "img_" + clave(url) + ".png");
        if (!archivo.exists()) {
            return null;
        }
        Bitmap deDisco = BitmapFactory.decodeFile(archivo.getAbsolutePath());
        if (deDisco == null) {
            //noinspection ResultOfMethodCallIgnored
            archivo.delete();
            return null;
        }
        memoria.put(url, deDisco);
        return deDisco;
    }

    public void guardarImagen(String url, Bitmap imagen) throws IOException {
        memoria.put(url, imagen);
        File archivo = new File(carpeta, "img_" + clave(url) + ".png");
        try (FileOutputStream salida = new FileOutputStream(archivo)) {
            imagen.compress(Bitmap.CompressFormat.PNG, 100, salida);
        }
        recortarImagenes();
    }

    /** Si hay más de MAX_IMAGENES_EN_DISCO archivos, borra los más antiguos. */
    private void recortarImagenes() {
        File[] imagenes = carpeta.listFiles((dir, nombre) -> nombre.startsWith("img_"));
        if (imagenes == null || imagenes.length <= MAX_IMAGENES_EN_DISCO) {
            return;
        }
        Arrays.sort(imagenes, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < imagenes.length - MAX_IMAGENES_EN_DISCO; i++) {
            //noinspection ResultOfMethodCallIgnored
            imagenes[i].delete();
        }
    }

    /** Borra todo lo guardado (lista, fichas e imágenes). */
    public void limpiar() {
        memoria.evictAll();
        File[] archivos = carpeta.listFiles();
        if (archivos != null) {
            for (File f : archivos) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    // ------------------------------------------------------------------ Utilidades
    private static long edad(File archivo) {
        return Math.max(0, System.currentTimeMillis() - archivo.lastModified());
    }

    /** Nombre de archivo seguro a partir de un texto (título o URL). */
    private static String clave(String texto) {
        return Integer.toHexString(texto.hashCode()) + "_" + texto.length();
    }

    private static String leerTexto(File archivo) throws IOException {
        return new String(Files.readAllBytes(archivo.toPath()), StandardCharsets.UTF_8);
    }

    /** Escribe en un archivo temporal y lo renombra: nunca queda un JSON a medias. */
    private static void escribirTexto(File destino, String texto) throws IOException {
        File temporal = new File(destino.getParentFile(), destino.getName() + ".tmp");
        try (FileOutputStream salida = new FileOutputStream(temporal)) {
            salida.write(texto.getBytes(StandardCharsets.UTF_8));
        }
        Files.move(temporal.toPath(), destino.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
