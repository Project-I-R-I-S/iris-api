package com.iris.nutrition.catalog.importer;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Minimal reader for the first sheet of an .xlsx file using only the JDK
 * (an .xlsx is a zip of XML parts), so importing a dataset doesn't need a
 * spreadsheet library. Returns each data row keyed by the header row.
 *
 * <p>Hardened for untrusted files: DTDs and external entities are disabled
 * (no XXE), and each zip part is capped in size (no zip bombs).
 */
public final class XlsxReader {

    private static final long MAX_PART_BYTES = 64L * 1024 * 1024;

    private XlsxReader() { }

    public static List<Map<String, String>> readFirstSheet(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<String> shared = zip.getEntry("xl/sharedStrings.xml") == null
                    ? List.of()
                    : readSharedStrings(readPart(zip, "xl/sharedStrings.xml"));
            List<List<String>> rows = readRows(readPart(zip, "xl/worksheets/sheet1.xml"), shared);
            if (rows.isEmpty()) return List.of();

            List<String> header = rows.get(0);
            List<Map<String, String>> out = new ArrayList<>(rows.size() - 1);
            for (List<String> row : rows.subList(1, rows.size())) {
                Map<String, String> record = new LinkedHashMap<>();
                for (int i = 0; i < header.size(); i++) {
                    record.put(header.get(i).trim(), i < row.size() ? row.get(i) : "");
                }
                out.add(record);
            }
            return out;
        } catch (XMLStreamException e) {
            throw new IOException("Malformed spreadsheet XML", e);
        }
    }

    private static byte[] readPart(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) throw new IOException("Missing part " + name);
        try (InputStream in = zip.getInputStream(entry)) {
            byte[] data = in.readNBytes((int) Math.min(MAX_PART_BYTES + 1, Integer.MAX_VALUE - 8));
            if (data.length > MAX_PART_BYTES) throw new IOException("Spreadsheet part too large: " + name);
            return data;
        }
    }

    private static XMLStreamReader parser(byte[] xml) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory.createXMLStreamReader(new ByteArrayInputStream(xml));
    }

    private static List<String> readSharedStrings(byte[] xml) throws XMLStreamException {
        List<String> strings = new ArrayList<>();
        XMLStreamReader r = parser(xml);
        StringBuilder current = null;
        boolean inText = false;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT) {
                if ("si".equals(r.getLocalName())) current = new StringBuilder();
                else if ("t".equals(r.getLocalName())) inText = true;
            } else if (ev == XMLStreamConstants.CHARACTERS && inText && current != null) {
                current.append(r.getText());
            } else if (ev == XMLStreamConstants.END_ELEMENT) {
                if ("t".equals(r.getLocalName())) inText = false;
                else if ("si".equals(r.getLocalName()) && current != null) {
                    strings.add(current.toString());
                    current = null;
                }
            }
        }
        return strings;
    }

    private static List<List<String>> readRows(byte[] xml, List<String> shared) throws XMLStreamException {
        List<List<String>> rows = new ArrayList<>();
        XMLStreamReader r = parser(xml);
        Map<Integer, String> row = null;
        String cellRef = null;
        String cellType = null;
        StringBuilder value = null;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT) {
                switch (r.getLocalName()) {
                    case "row" -> row = new HashMap<>();
                    case "c" -> {
                        cellRef = r.getAttributeValue(null, "r");
                        cellType = r.getAttributeValue(null, "t");
                        value = new StringBuilder();
                    }
                    default -> { }
                }
            } else if (ev == XMLStreamConstants.CHARACTERS && value != null) {
                value.append(r.getText());
            } else if (ev == XMLStreamConstants.END_ELEMENT) {
                if ("c".equals(r.getLocalName()) && row != null && cellRef != null) {
                    String text = value == null ? "" : value.toString();
                    if ("s".equals(cellType) && !text.isBlank()) text = shared.get(Integer.parseInt(text.trim()));
                    row.put(columnIndex(cellRef), text);
                    value = null;
                } else if ("row".equals(r.getLocalName()) && row != null) {
                    int width = row.keySet().stream().mapToInt(Integer::intValue).max().orElse(-1) + 1;
                    List<String> cells = new ArrayList<>(width);
                    for (int i = 0; i < width; i++) cells.add(row.getOrDefault(i, ""));
                    rows.add(cells);
                    row = null;
                }
            }
        }
        return rows;
    }

    static int columnIndex(String cellRef) {
        int n = 0;
        for (char ch : cellRef.toCharArray()) {
            if (!Character.isLetter(ch)) break;
            n = n * 26 + (Character.toUpperCase(ch) - 'A' + 1);
        }
        return n - 1;
    }
}
