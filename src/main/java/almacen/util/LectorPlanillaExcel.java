package almacen.util;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Utilidad encargada de interpretar planillas de carga de stock e importación inicial
 * de catálogo en formato Microsoft Excel nativo (.xlsx, estándar OpenXML) y valores
 * separados por punto y coma o comas (.csv).
 * Incluye protecciones de seguridad contra XXE y contra bombas de descompresión (Zip Bombs).
 */
public class LectorPlanillaExcel {

    public static final long MAX_TAMANIO_ARCHIVO_BYTES = 10L * 1024L * 1024L;        // 10 MB comprimido
    public static final long MAX_BYTES_XML_DESCOMPRIMIDO = 25L * 1024L * 1024L;      // 25 MB descomprimido por entrada XML
    public static final int MAX_FILAS_PLANILLA = 20_000;
    private static final int MAX_COLUMNAS_LECTURA = 12;

    public static final String ENCABEZADO_PLANTILLA_CATALOGO =
            "codigo_barras;nombre;categoria;precio_compra;precio_venta;stock_actual;stock_minimo;es_pesable";

    /**
     * Genera una plantilla CSV lista para abrir con Excel en español (UTF-8 con BOM y separador ';')
     * con encabezados estándar y 3 productos de ejemplo (unitario completo, solo compra para recargo
     * automático y pesable por kilo).
     */
    public void generarPlantillaCatalogoCsv(File archivoDestino) throws IOException {
        if (archivoDestino == null) {
            throw new IOException("Debe indicar una ruta válida para guardar la plantilla.");
        }
        File padre = archivoDestino.getParentFile();
        if (padre != null && !padre.exists() && !padre.mkdirs()) {
            throw new IOException("No se pudo crear la carpeta destino: " + padre.getAbsolutePath());
        }
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(archivoDestino), StandardCharsets.UTF_8))) {
            // BOM UTF-8 para que Microsoft Excel en Windows reconozca tildes y ñ sin corromper caracteres
            writer.write('\uFEFF');
            writer.write(ENCABEZADO_PLANTILLA_CATALOGO);
            writer.newLine();
            writer.write("7790895000111;Coca-Cola 2.25L;Bebidas;2100.00;3000.00;24;6;NO");
            writer.newLine();
            writer.write("7791111000222;Yerba Mate 1Kg;Almacén;2800.00;;15;5;NO");
            writer.newLine();
            writer.write("2000101;Queso Cremoso x Kg;Fiambrería;5400.00;7600.00;8.5;2;SI");
            writer.newLine();
        }
    }

    public List<FilaCargaStock> interpretarArchivo(File archivo) throws IOException {
        if (archivo == null || !archivo.exists()) {
            throw new IOException("El archivo seleccionado no existe.");
        }
        if (archivo.length() > MAX_TAMANIO_ARCHIVO_BYTES) {
            throw new IOException("El archivo excede el tamaño máximo permitido (10 MB).");
        }
        String nombreMinuscula = archivo.getName().toLowerCase(Locale.ROOT);
        if (nombreMinuscula.endsWith(".xlsx")) {
            return leerPlanillaXlsx(archivo);
        } else if (nombreMinuscula.endsWith(".csv") || nombreMinuscula.endsWith(".txt")) {
            return leerPlanillaCsv(archivo);
        } else if (nombreMinuscula.endsWith(".xls")) {
            throw new IOException("El formato antiguo Excel 97-2003 (.xls) no se lee directamente. "
                    + "Ábralo en Excel o LibreOffice y guárdelo como Libro de Excel (.xlsx) o CSV UTF-8 (.csv).");
        } else {
            throw new IOException("Formato no soportado. Seleccione una planilla Excel (.xlsx) o (.csv).");
        }
    }

    private List<FilaCargaStock> leerPlanillaXlsx(File archivoXlsx) throws IOException {
        List<FilaCargaStock> resultado = new ArrayList<>();
        try (ZipFile zip = new ZipFile(archivoXlsx)) {
            List<String> sharedStrings = new ArrayList<>();

            ZipEntry entryShared = zip.getEntry("xl/sharedStrings.xml");
            if (entryShared != null) {
                validarTamanioDeclaradoZipEntry(entryShared);
                try (InputStream isShared = new InputStreamConLimite(
                        zip.getInputStream(entryShared), MAX_BYTES_XML_DESCOMPRIMIDO)) {
                    Document docShared = parsearXmlSeguro(isShared);
                    NodeList nodosSi = docShared.getElementsByTagName("si");
                    for (int i = 0; i < nodosSi.getLength(); i++) {
                        Element elSi = (Element) nodosSi.item(i);
                        NodeList nodosT = elSi.getElementsByTagName("t");
                        StringBuilder sbTexto = new StringBuilder();
                        for (int j = 0; j < nodosT.getLength(); j++) {
                            sbTexto.append(nodosT.item(j).getTextContent());
                        }
                        sharedStrings.add(sbTexto.toString().trim());
                    }
                }
            }

            ZipEntry entrySheet = zip.getEntry("xl/worksheets/sheet1.xml");
            if (entrySheet == null) {
                throw new IOException("No se encontró la hoja principal (sheet1.xml) dentro del archivo .xlsx.");
            }
            validarTamanioDeclaradoZipEntry(entrySheet);

            try (InputStream isSheet = new InputStreamConLimite(
                    zip.getInputStream(entrySheet), MAX_BYTES_XML_DESCOMPRIMIDO)) {
                Document docSheet = parsearXmlSeguro(isSheet);
                NodeList filasXml = docSheet.getElementsByTagName("row");
                if (filasXml.getLength() > MAX_FILAS_PLANILLA) {
                    throw new IOException("La planilla supera el máximo permitido de " + MAX_FILAS_PLANILLA + " filas.");
                }
                MapaColumnasCatalogo mapaCatalogo = null;
                for (int r = 0; r < filasXml.getLength(); r++) {
                    Element filaEl = (Element) filasXml.item(r);
                    int numFilaExcel = r + 1;
                    String atrR = filaEl.getAttribute("r");
                    if (atrR != null && !atrR.isEmpty()) {
                        try {
                            numFilaExcel = Integer.parseInt(atrR);
                        } catch (NumberFormatException exIgnorado) {
                            numFilaExcel = r + 1;
                        }
                    }

                    String[] valoresCols = crearArregloColumnasVacio();
                    NodeList celdasXml = filaEl.getElementsByTagName("c");

                    for (int c = 0; c < celdasXml.getLength(); c++) {
                        Element celdaEl = (Element) celdasXml.item(c);
                        String refCelda = celdaEl.getAttribute("r");
                        int indiceCol = obtenerIndiceColumnaDesdeReferencia(refCelda, c);
                        if (indiceCol >= 0 && indiceCol < valoresCols.length) {
                            valoresCols[indiceCol] = extraerValorCeldaXlsx(celdaEl, sharedStrings);
                        }
                    }

                    if (mapaCatalogo == null && resultado.isEmpty()) {
                        MapaColumnasCatalogo detectado = detectarCabeceraCatalogo(valoresCols);
                        if (detectado != null) {
                            mapaCatalogo = detectado;
                            continue;
                        }
                    }

                    FilaCargaStock filaInterpretada = (mapaCatalogo != null)
                            ? construirFilaCatalogoExtendida(numFilaExcel, valoresCols, mapaCatalogo)
                            : construirFilaDesdeColumnas(numFilaExcel, valoresCols);
                    if (filaInterpretada != null) {
                        resultado.add(filaInterpretada);
                    }
                }
            }
        } catch (IOException ioEx) {
            throw ioEx;
        } catch (Exception e) {
            throw new IOException("Error al interpretar la planilla Excel (.xlsx): " + e.getMessage(), e);
        }
        return resultado;
    }

    private void validarTamanioDeclaradoZipEntry(ZipEntry entry) throws IOException {
        long size = entry.getSize();
        if (size > MAX_BYTES_XML_DESCOMPRIMIDO) {
            throw new IOException("Entrada XML comprimida excede el límite de seguridad permitido (posible Zip Bomb).");
        }
    }

    private List<FilaCargaStock> leerPlanillaCsv(File archivoCsv) throws IOException {
        List<FilaCargaStock> resultado = new ArrayList<>();
        try (BufferedReader lector = new BufferedReader(
                new InputStreamReader(
                        new InputStreamConLimite(new FileInputStream(archivoCsv), MAX_BYTES_XML_DESCOMPRIMIDO),
                        StandardCharsets.UTF_8))) {
            String linea;
            int numLinea = 0;
            MapaColumnasCatalogo mapaCatalogo = null;
            String separadorDetectado = null;

            while ((linea = lector.readLine()) != null) {
                numLinea = numLinea + 1;
                if (numLinea > MAX_FILAS_PLANILLA) {
                    throw new IOException("El archivo CSV supera el máximo permitido de " + MAX_FILAS_PLANILLA + " líneas.");
                }
                if (numLinea == 1 && !linea.isEmpty() && linea.charAt(0) == '\uFEFF') {
                    linea = linea.substring(1);
                }
                String limpia = linea.trim();
                if (limpia.isEmpty()) {
                    continue;
                }
                String separador = separadorDetectado != null
                        ? separadorDetectado
                        : (limpia.contains(";") ? ";" : ",");
                List<String> partes = dividirLineaCsv(limpia, separador.charAt(0));
                String[] valoresCols = crearArregloColumnasVacio();
                for (int i = 0; i < partes.size() && i < valoresCols.length; i++) {
                    valoresCols[i] = partes.get(i).trim();
                }

                if (mapaCatalogo == null && resultado.isEmpty()) {
                    MapaColumnasCatalogo detectado = detectarCabeceraCatalogo(valoresCols);
                    if (detectado != null) {
                        mapaCatalogo = detectado;
                        separadorDetectado = separador;
                        continue;
                    }
                }

                FilaCargaStock filaInterpretada = (mapaCatalogo != null)
                        ? construirFilaCatalogoExtendida(numLinea, valoresCols, mapaCatalogo)
                        : construirFilaDesdeColumnas(numLinea, valoresCols);
                if (filaInterpretada != null) {
                    resultado.add(filaInterpretada);
                }
            }
        }
        return resultado;
    }

    /**
     * Divide una línea CSV respetando comillas dobles (por ejemplo "1.200,50" o "Galletitas; pack").
     */
    private List<String> dividirLineaCsv(String linea, char separador) {
        List<String> campos = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean enComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char ch = linea.charAt(i);
            if (ch == '"') {
                if (enComillas && i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
                    actual.append('"');
                    i++;
                } else {
                    enComillas = !enComillas;
                }
            } else if (ch == separador && !enComillas) {
                campos.add(actual.toString().trim());
                actual.setLength(0);
            } else {
                actual.append(ch);
            }
        }
        campos.add(actual.toString().trim());
        return campos;
    }

    private String[] crearArregloColumnasVacio() {
        String[] arr = new String[MAX_COLUMNAS_LECTURA];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = "";
        }
        return arr;
    }

    /**
     * Detecta si la fila corresponde a un encabezado extendido de importación de catálogo
     * (por ejemplo la plantilla oficial de 8 columnas o variantes con categoría/costo/stock mínimo/pesable).
     * Devuelve {@code null} para encabezados clásicos de 4 columnas (Codigo;Producto;Cantidad;Precio)
     * con el fin de preservar compatibilidad total con el parser legacy.
     */
    private MapaColumnasCatalogo detectarCabeceraCatalogo(String[] cols) {
        int idxCodigo = -1;
        int idxNombre = -1;
        int idxCategoria = -1;
        int idxCompra = -1;
        int idxVenta = -1;
        int idxStock = -1;
        int idxStockMin = -1;
        int idxPesable = -1;
        boolean tieneMarcadorExtendido = false;

        for (int i = 0; i < cols.length; i++) {
            String token = normalizarEncabezado(cols[i]);
            if (token.isEmpty()) {
                continue;
            }
            if (idxCodigo < 0 && (token.equals("codigo") || token.equals("codigo_barras")
                    || token.equals("cod_barras") || token.equals("codigobarras")
                    || token.equals("ean") || token.equals("sku"))) {
                idxCodigo = i;
                if (token.contains("barras") || token.equals("ean") || token.equals("sku")) {
                    tieneMarcadorExtendido = true;
                }
            } else if (idxNombre < 0 && (token.equals("nombre") || token.equals("producto")
                    || token.equals("descripcion") || token.equals("articulo"))) {
                idxNombre = i;
            } else if (idxCategoria < 0 && (token.equals("categoria") || token.equals("rubro")
                    || token.equals("familia"))) {
                idxCategoria = i;
                tieneMarcadorExtendido = true;
            } else if (idxCompra < 0 && (token.equals("precio_compra") || token.equals("precio_costo")
                    || token.equals("costo") || token.equals("compra") || token.equals("preciocompra")
                    || token.equals("preciocosto"))) {
                idxCompra = i;
                tieneMarcadorExtendido = true;
            } else if (idxVenta < 0 && (token.equals("precio_venta") || token.equals("precio_unitario")
                    || token.equals("venta") || token.equals("pvp") || token.equals("precioventa")
                    || token.equals("precio"))) {
                idxVenta = i;
                if (!token.equals("precio")) {
                    tieneMarcadorExtendido = true;
                }
            } else if (idxStock < 0 && (token.equals("stock_actual") || token.equals("stock")
                    || token.equals("cantidad") || token.equals("existencia") || token.equals("stockactual"))) {
                idxStock = i;
                if (token.contains("stock")) {
                    tieneMarcadorExtendido = true;
                }
            } else if (idxStockMin < 0 && (token.equals("stock_minimo") || token.equals("stock_min")
                    || token.equals("minimo") || token.equals("stockminimo"))) {
                idxStockMin = i;
                tieneMarcadorExtendido = true;
            } else if (idxPesable < 0 && (token.equals("es_pesable") || token.equals("pesable")
                    || token.equals("por_peso") || token.equals("espesable"))) {
                idxPesable = i;
                tieneMarcadorExtendido = true;
            }
        }

        if (idxCodigo >= 0 && tieneMarcadorExtendido) {
            return new MapaColumnasCatalogo(idxCodigo, idxNombre, idxCategoria,
                    idxCompra, idxVenta, idxStock, idxStockMin, idxPesable);
        }
        return null;
    }

    private String normalizarEncabezado(String texto) {
        if (texto == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    private FilaCargaStock construirFilaCatalogoExtendida(int numFila, String[] cols, MapaColumnasCatalogo mapa) {
        boolean todaVacia = true;
        for (int i = 0; i < cols.length; i++) {
            if (cols[i] != null && !cols[i].trim().isEmpty()) {
                todaVacia = false;
                break;
            }
        }
        if (todaVacia) {
            return null;
        }

        String codigo = limpiarCodigoBarras(obtenerColumna(cols, mapa.idxCodigo));
        String nombre = obtenerColumna(cols, mapa.idxNombre);
        String categoria = obtenerColumna(cols, mapa.idxCategoria);

        // Ignorar filas decorativas de notas/totales o encabezados repetidos
        String codLower = codigo.toLowerCase(Locale.ROOT);
        if (codLower.startsWith("#") || codLower.contains("codigo_barras")
                || codLower.equals("codigo") || codLower.equals("total")
                || codLower.startsWith("nota")) {
            return null;
        }

        double precioCompra = intentarParsearMoneda(obtenerColumna(cols, mapa.idxCompra));
        double precioVenta = intentarParsearMoneda(obtenerColumna(cols, mapa.idxVenta));

        String stockTxt = obtenerColumna(cols, mapa.idxStock);
        double stockActual = stockTxt.isEmpty() ? 0.0 : intentarParsearDoubleConSigno(stockTxt);

        String stockMinTxt = obtenerColumna(cols, mapa.idxStockMinimo);
        double stockMinimo = stockMinTxt.isEmpty() ? 5.0 : intentarParsearDoubleConSigno(stockMinTxt);
        if (stockMinimo < 0) {
            stockMinimo = 5.0;
        }

        Boolean esPesable = parsearBooleanoPesable(obtenerColumna(cols, mapa.idxPesable));

        return new FilaCargaStock(
                numFila,
                codigo,
                nombre,
                categoria.isEmpty() ? "Almacén" : categoria,
                precioCompra,
                precioVenta,
                stockActual,
                stockMinimo,
                esPesable,
                true,
                FilaCargaStock.ACCION_PENDIENTE);
    }

    private String obtenerColumna(String[] cols, int idx) {
        if (idx < 0 || idx >= cols.length || cols[idx] == null) {
            return "";
        }
        return cols[idx].trim();
    }

    private String limpiarCodigoBarras(String crudo) {
        if (crudo == null) {
            return "";
        }
        String limpio = crudo.trim();
        if (limpio.isEmpty()) {
            return "";
        }
        if (limpio.endsWith(".0")) {
            limpio = limpio.substring(0, limpio.length() - 2);
        } else if (limpio.matches("^[0-9]+(\\.[0-9]+)?[eE][+-]?[0-9]+$")) {
            // Si Excel exportó un EAN-13 en notación científica (ej. 7.790895E+12), recuperarlo entero
            try {
                limpio = new BigDecimal(limpio).toBigInteger().toString();
            } catch (NumberFormatException ignored) {
                // Conservar valor original si no puede convertirse
            }
        }
        return limpio;
    }

    private Boolean parsearBooleanoPesable(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return null;
        }
        String norm = normalizarEncabezado(texto);
        if (norm.equals("si") || norm.equals("s") || norm.equals("true")
                || norm.equals("1") || norm.equals("kg") || norm.equals("pesable")
                || norm.equals("peso") || norm.equals("verdadero")) {
            return Boolean.TRUE;
        }
        if (norm.equals("no") || norm.equals("n") || norm.equals("false")
                || norm.equals("0") || norm.equals("unidad") || norm.equals("u")
                || norm.equals("falso")) {
            return Boolean.FALSE;
        }
        return null;
    }

    private FilaCargaStock construirFilaDesdeColumnas(int numFila, String[] cols) {
        String colA = limpiarCodigoBarras(cols[0]);
        String colB = cols[1] != null ? cols[1].trim() : "";
        String colC = cols[2] != null ? cols[2].trim() : "";
        String colD = cols[3] != null ? cols[3].trim() : "";

        if (colA.isEmpty()) {
            return null;
        }

        String colAMinus = colA.toLowerCase(Locale.ROOT);
        String colBMinus = colB.toLowerCase(Locale.ROOT);
        if (colAMinus.contains("codigo") || colAMinus.contains("código")
                || colAMinus.contains("planilla") || colAMinus.contains("instrucc")
                || colAMinus.contains("total") || colAMinus.contains("nota")
                || colBMinus.contains("total") || colBMinus.contains("lote")) {
            return null;
        }

        char primerChar = colA.charAt(0);
        if (!Character.isDigit(primerChar)) {
            return null;
        }

        double cantidad;
        String nombre;
        String categoria = "Almacén";
        double precioOpcional;

        Double cantEnB = intentarParsearNumero(colB);
        Double cantEnC = intentarParsearNumero(colC);

        if (cantEnB != null && (cantEnC == null || colC.isEmpty())) {
            cantidad = cantEnB.doubleValue();
            nombre = colC;
            precioOpcional = intentarParsearMoneda(colD);
        } else if (cantEnC != null) {
            nombre = colB;
            cantidad = cantEnC.doubleValue();
            precioOpcional = intentarParsearMoneda(colD);
        } else {
            return null;
        }

        if (cantidad <= 0) {
            return null;
        }

        return new FilaCargaStock(numFila, colA, nombre, categoria, cantidad, precioOpcional, "PENDIENTE");
    }

    private Double intentarParsearNumero(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return null;
        }
        try {
            return Double.valueOf(Double.parseDouble(normalizarNumeroDecimal(texto)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private double intentarParsearMoneda(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return 0.0;
        }
        try {
            double val = Double.parseDouble(normalizarNumeroDecimal(texto));
            return val >= 0 ? val : 0.0;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private double intentarParsearDoubleConSigno(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(normalizarNumeroDecimal(texto));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /**
     * Normaliza montos con símbolo $, espacios y separadores de miles/decimales
     * tanto en formato argentino ("1.550,50") como estadounidense ("1,550.50" o "1550.50").
     */
    private String normalizarNumeroDecimal(String texto) {
        String limpio = texto.replace("$", "").replace(" ", "").trim();
        int idxUltimaComa = limpio.lastIndexOf(',');
        int idxUltimoPunto = limpio.lastIndexOf('.');
        if (idxUltimaComa >= 0 && idxUltimoPunto >= 0) {
            if (idxUltimaComa > idxUltimoPunto) {
                // Formato 1.550,50 -> quitar puntos de miles y cambiar coma por punto
                limpio = limpio.replace(".", "").replace(",", ".");
            } else {
                // Formato 1,550.50 -> quitar comas de miles
                limpio = limpio.replace(",", "");
            }
        } else if (idxUltimaComa >= 0) {
            limpio = limpio.replace(",", ".");
        }
        return limpio;
    }

    private int obtenerIndiceColumnaDesdeReferencia(String refCelda, int indicePorDefecto) {
        if (refCelda == null || refCelda.isEmpty()) {
            return indicePorDefecto;
        }
        int col = 0;
        for (int i = 0; i < refCelda.length(); i++) {
            char ch = refCelda.charAt(i);
            if (Character.isLetter(ch)) {
                col = col * 26 + (Character.toUpperCase(ch) - 'A' + 1);
            } else {
                break;
            }
        }
        if (col > 0) {
            return col - 1;
        }
        return indicePorDefecto;
    }

    private String extraerValorCeldaXlsx(Element celdaEl, List<String> sharedStrings) {
        String tipo = celdaEl.getAttribute("t");
        if ("inlineStr".equals(tipo)) {
            NodeList nodosT = celdaEl.getElementsByTagName("t");
            if (nodosT.getLength() > 0) {
                return nodosT.item(0).getTextContent().trim();
            }
            return "";
        }

        NodeList nodosV = celdaEl.getElementsByTagName("v");
        if (nodosV.getLength() == 0) {
            return "";
        }
        String valorCrudo = nodosV.item(0).getTextContent().trim();

        if ("s".equals(tipo)) {
            try {
                int idx = Integer.parseInt(valorCrudo);
                if (idx >= 0 && idx < sharedStrings.size()) {
                    return sharedStrings.get(idx);
                }
            } catch (NumberFormatException e) {
                return valorCrudo;
            }
        }
        return valorCrudo;
    }

    private Document parsearXmlSeguro(InputStream is) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        return builder.parse(is);
    }

    private static final class MapaColumnasCatalogo {
        final int idxCodigo;
        final int idxNombre;
        final int idxCategoria;
        final int idxCompra;
        final int idxVenta;
        final int idxStock;
        final int idxStockMinimo;
        final int idxPesable;

        MapaColumnasCatalogo(int idxCodigo, int idxNombre, int idxCategoria,
                             int idxCompra, int idxVenta, int idxStock,
                             int idxStockMinimo, int idxPesable) {
            this.idxCodigo = idxCodigo;
            this.idxNombre = idxNombre;
            this.idxCategoria = idxCategoria;
            this.idxCompra = idxCompra;
            this.idxVenta = idxVenta;
            this.idxStock = idxStock;
            this.idxStockMinimo = idxStockMinimo;
            this.idxPesable = idxPesable;
        }
    }

    /**
     * Wrapper de {@link InputStream} que corta inmediatamente la lectura si el flujo descomprimido
     * supera un máximo de bytes permitido, protegiendo la memoria JVM contra Zip Bombs.
     */
    static final class InputStreamConLimite extends FilterInputStream {

        private final long limiteBytes;
        private long bytesLeidos = 0L;

        InputStreamConLimite(InputStream in, long limiteBytes) {
            super(in);
            this.limiteBytes = limiteBytes;
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b != -1) {
                incrementarYValidar(1);
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) {
                incrementarYValidar(n);
            }
            return n;
        }

        private void incrementarYValidar(int cantidad) throws IOException {
            bytesLeidos += cantidad;
            if (bytesLeidos > limiteBytes) {
                throw new IOException("El contenido descomprimido excede el límite de seguridad permitido ("
                        + limiteBytes + " bytes).");
            }
        }
    }
}
