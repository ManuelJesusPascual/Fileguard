package com.mjpascual.fileguard.controller;

import com.mjpascual.fileguard.model.ValidationResult;
import com.mjpascual.fileguard.model.ValidationSchema;
import com.mjpascual.fileguard.service.CsvValidationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

import java.util.Locale;


/**
 *
 * This controller provides endpoints for validating uploaded files (currently CSV)
 * against user-defined schemas. It handles multipart form data requests containing
 * both the file to validate and a JSON schema definition.
 *
 */
@RestController
@RequestMapping("/api/")
public class ValidationController {

    private final CsvValidationService csvValidationService;
    private final ObjectMapper objectMapper;

    public ValidationController(CsvValidationService csvValidationService, ObjectMapper objectMapper) {
        this.csvValidationService = csvValidationService;
        this.objectMapper = objectMapper;
    }

    /**
     * Validates an uploaded CSV file against a provided schema.
     * This endpoint accepts a multipart form data request containing:
     *
     * - A CSV file to validate
     * - A JSON schema defining validation rules (required fields, data types, etc.)
     * The method performs the following validations:
     * - Checks that the uploaded file has a .csv extension
     * - Parses and validates the schema JSON structure
     * - Delegates to the validation service for detailed content validation
     *
     * @param file the CSV file to validate, uploaded as multipart/form-data
     * @param schemaJson the validation schema as a JSON string, defining rules and constraints
     * @return a ValidationResult object containing validation status and any detected errors
     * @throws ResponseStatusException if the file is not a CSV or the schema JSON cannot be parsed
     */
    @PostMapping(value = "/validate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ValidationResult validate(
            @RequestPart("file") MultipartFile file,
            @RequestPart("schema") String schemaJson
    ) {
        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only CSV files are accepted");
        }

        return csvValidationService.validate(file, parseSchema(schemaJson));
    }

    private ValidationSchema parseSchema(String schemaJson) {
        try {
            return objectMapper.readerFor(ValidationSchema.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(schemaJson);
        } catch (UnrecognizedPropertyException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown schema field: " + e.getPropertyName(), e);
        } catch (JacksonException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Schema is not valid JSON or does not match the expected structure", e);
        }
    }
}
