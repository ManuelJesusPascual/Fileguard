package com.mjpascual.fileguard.util;

import com.mjpascual.fileguard.exception.InvalidInputException;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.RFC4180Parser;
import com.opencsv.exceptions.CsvValidationException;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * Utility class for parsing CSV files into structured data.
 * This parser uses OpenCSV to read CSV files with headers and converts
 * each row into a map where keys are column names and values are cell contents.
 */
public final class CsvParser {

    private CsvParser() {
    }
    /**
     * Parses a CSV file from a multipart file upload into a list of maps.
     * Each map represents a row in the CSV, with column headers as keys and cell values as values.
     * The CSV is read using UTF-8 encoding and the first row is treated as the header.
     * Rows with no content are kept, with an empty value in every column.
     *
     * @param file the multipart file containing the CSV data
     * @return a list of maps, where each map represents a row with column-to-value mappings
     * @throws InvalidInputException if the file is not a readable CSV with unique headers
     */
    public static List<Map<String, String>> parse(MultipartFile file) {
        try (
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)
                );
                // OpenCSV's default parser treats backslash as an escape; RFC 4180 does not.
                CSVReader csvReader = new CSVReaderBuilder(reader)
                        .withCSVParser(new RFC4180Parser())
                        .build()
        ) {
            // Excel writes a byte order mark that would otherwise become part of the first header.
            reader.mark(1);
            if (reader.read() != 0xFEFF) {
                reader.reset();
            }

            List<Map<String, String>> rows = new ArrayList<>();
            String[] header = csvReader.readNext();
            if (header == null) {
                return rows;
            }
            if (Arrays.stream(header).distinct().count() != header.length) {
                throw new InvalidInputException("CSV header has duplicate column names");
            }

            String[] values;
            while ((values = csvReader.readNext()) != null) {
                boolean empty = Arrays.stream(values).allMatch(String::isBlank);
                if (!empty && values.length != header.length) {
                    throw new InvalidInputException("CSV line " + csvReader.getLinesRead()
                            + ": expected " + header.length + " fields, found " + values.length);
                }

                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < header.length; i++) {
                    row.put(header[i], empty ? "" : values[i]);
                }
                rows.add(row);
            }

            return rows;

        } catch (IOException | CsvValidationException e) {
            throw new InvalidInputException("Error parsing CSV", e);
        }
    }

}
