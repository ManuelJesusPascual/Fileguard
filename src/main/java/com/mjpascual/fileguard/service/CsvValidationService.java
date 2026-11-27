package com.mjpascual.fileguard.service;

import com.mjpascual.fileguard.exception.InvalidInputException;
import com.mjpascual.fileguard.model.ColumnRule;
import com.mjpascual.fileguard.model.SchemaOptions;
import com.mjpascual.fileguard.model.ValidationError;
import com.mjpascual.fileguard.model.ValidationResult;
import com.mjpascual.fileguard.model.ValidationSchema;
import com.mjpascual.fileguard.util.CsvParser;
import com.mjpascual.fileguard.util.CsvUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.util.ObjectUtils.isEmpty;


/**
 * Service for validating CSV files against defined schemas.
 * This service processes uploaded CSV files, applies validation rules from the schema,
 * and returns detailed error reports for any violations found.
 */
@Service
public class CsvValidationService {

    private static final Logger log = LoggerFactory.getLogger(CsvValidationService.class);

    /**
     * Validates a CSV file against a provided validation schema.
     * The method parses the CSV file, iterates through each row, and checks each column
     * against the rules defined in the schema. Validation includes checking for required
     * fields and data type conformity.
     *
     * @param file the multipart file containing the CSV data to validate
     * @param schema the validation schema containing column rules and constraints
     * @return a ValidationResult containing the validation status and list of errors found
     * @throws InvalidInputException if the schema or the CSV cannot be validated
     */
    public ValidationResult validate(MultipartFile file, ValidationSchema schema) {

        checkSchema(schema);

        List<Map<String, String>> rows = CsvParser.parse(file);

        if (rows.isEmpty()) {
            throw new InvalidInputException("CSV has no data rows");
        }

        int rowNumber = 1; //Header is 0
        List<ValidationError> errors = new ArrayList<>();

        Map<String, ColumnRule> columns = new LinkedHashMap<>(schema.getColumns());
        for (String column : schema.getColumns().keySet()) {
            if (!rows.getFirst().containsKey(column)) {
                errors.add(new ValidationError(0, column, "Column not found in CSV header"));
                columns.remove(column);
            }
        }

        SchemaOptions options = schema.getOptions() != null ? schema.getOptions() : new SchemaOptions();
        Map<Map<String, String>, Integer> firstSeen = new HashMap<>();

        for (Map<String, String> row : rows) {
            if (row.values().stream().allMatch(String::isBlank)) {
                if (!options.isAllowEmptyRows()) {
                    errors.add(new ValidationError(rowNumber, null, "Empty row"));
                }
                rowNumber++;
                continue;
            }

            if (!options.isAllowDuplicates()) {
                Integer original = firstSeen.putIfAbsent(row, rowNumber);
                if (original != null) {
                    errors.add(new ValidationError(rowNumber, null, "Duplicate of row " + original));
                }
            }

            for (Map.Entry<String, ColumnRule> entry : columns.entrySet()) {
                String column = entry.getKey();
                ColumnRule rule = entry.getValue();

                String value = row.get(column);

                // required
                if (rule.isRequired() && (value == null || value.isBlank())) {
                    errors.add(new ValidationError(rowNumber, column, "Required field is empty"));
                    continue;
                }

                // type validation
                CsvUtil.validateType(value, rule, rowNumber, column, errors);
            }
            rowNumber++;
        }

        // Counts only: cell values may be personal or financial data.
        log.info("Validated CSV: {} rows, {} errors", rows.size(), errors.size());
        return new ValidationResult(errors.isEmpty(), errors);
    }

    private static void checkSchema(ValidationSchema schema) {
        if (schema == null || isEmpty(schema.getColumns())) {
            throw new InvalidInputException("Schema must define at least one column");
        }
        schema.getColumns().forEach((column, rule) -> {
            if (rule == null || rule.getType() == null || !CsvUtil.SUPPORTED_TYPES.contains(rule.getType())) {
                throw new InvalidInputException("Column '" + column + "' needs a type, one of "
                        + CsvUtil.SUPPORTED_TYPES);
            }
            if (rule.getMin() != null && rule.getMax() != null && rule.getMin().compareTo(rule.getMax()) > 0) {
                throw new InvalidInputException("Column '" + column + "' has min greater than max");
            }
        });
    }
}
