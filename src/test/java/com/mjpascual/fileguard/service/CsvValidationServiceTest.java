package com.mjpascual.fileguard.service;

import com.mjpascual.fileguard.exception.InvalidInputException;
import com.mjpascual.fileguard.model.ColumnRule;
import com.mjpascual.fileguard.model.SchemaOptions;
import com.mjpascual.fileguard.model.ValidationError;
import com.mjpascual.fileguard.model.ValidationResult;
import com.mjpascual.fileguard.model.ValidationSchema;
import com.mjpascual.fileguard.util.CsvParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@SpringBootTest
class CsvValidationServiceTest {

    @Autowired
    private CsvValidationService csvValidationService;

    private ValidationSchema schema;

    @BeforeEach
    void setUp() {
        ColumnRule emailRule = new ColumnRule();
        emailRule.setRequired(true);
        emailRule.setType("email");

        ColumnRule priceRule = new ColumnRule();
        priceRule.setRequired(true);
        priceRule.setType("number");
        priceRule.setMin(BigDecimal.ZERO);

        Map<String, ColumnRule> columns = new HashMap<>();
        columns.put("email", emailRule);
        columns.put("price", priceRule);

        SchemaOptions options = new SchemaOptions();
        options.setAllowEmptyRows(false);
        options.setAllowDuplicates(true);

        schema = new ValidationSchema();
        schema.setColumns(columns);
        schema.setOptions(options);
    }

    @Test
    void acceptsAValidCsv() {
        String csv = "email,price\n" +
                     "test@test.com,10\n" +
                     "hola@hola.com,5";
        MultipartFile file = new MockMultipartFile(
                "file", "test.csv", "text/csv", csv.getBytes()
        );

        ValidationResult result = csvValidationService.validate(file, schema);

        Assertions.assertTrue(result.isValid());
        Assertions.assertTrue(result.getErrors().isEmpty());
    }

    @Test
    void reportsEveryInvalidValue() {
        String csv = "email,price\n" +
                     "bademail,-5\n" +
                     ",10";
        MultipartFile file = new MockMultipartFile(
                "file", "test.csv", "text/csv", csv.getBytes()
        );

        ValidationResult result = csvValidationService.validate(file, schema);

        Assertions.assertFalse(result.isValid());
        Assertions.assertEquals(3, result.getErrors().size());
        Assertions.assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.getColumn().equals("email")));
        Assertions.assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.getColumn().equals("price")));
    }

    @Test
    void reportsTheDataRowNumberOfEachError() {
        String csv = "email,price\na@a.com,1\nb@b.com,2\n,3";
        MultipartFile file = new MockMultipartFile("file", "test.csv", "text/csv", csv.getBytes());

        ValidationResult result = csvValidationService.validate(file, schema);

        Assertions.assertEquals(3, result.getErrors().get(0).getRow());
    }

    @Test
    void reportsDuplicateRowsUnlessAllowed() {
        MultipartFile file = csv("email,price\na@a.com,1\na@a.com,1");
        Assertions.assertTrue(csvValidationService.validate(file, schema).isValid());

        schema.getOptions().setAllowDuplicates(false);
        ValidationError error = csvValidationService.validate(file, schema).getErrors().get(0);

        Assertions.assertEquals(2, error.getRow());
        Assertions.assertEquals("Duplicate of row 1", error.getMessage());
    }

    @Test
    void reportsEmptyRowsUnlessAllowed() {
        MultipartFile file = csv("email,price\na@a.com,1\n\n,\nb@b.com,2");

        ValidationResult rejected = csvValidationService.validate(file, schema);
        Assertions.assertEquals(List.of(2, 3),
                rejected.getErrors().stream().map(ValidationError::getRow).toList());

        schema.getOptions().setAllowEmptyRows(true);
        Assertions.assertTrue(csvValidationService.validate(file, schema).isValid());
    }

    @Test
    void rejectsDuplicateHeaderNames() {
        MultipartFile file = csv("email,email\na,b");

        Assertions.assertThrows(InvalidInputException.class,
                () -> csvValidationService.validate(file, schema));
    }

    @Test
    void ignoresTheByteOrderMark() {
        MultipartFile file = csv((char) 0xFEFF + "email,price\na@a.com,1");

        Assertions.assertTrue(csvValidationService.validate(file, schema).isValid());
    }

    @Test
    void rejectsValuesThatAreNotDecimalNumbers() {
        MultipartFile file = csv("email,price\na@a.com,NaN\nb@b.com,Infinity");

        Assertions.assertEquals(2, csvValidationService.validate(file, schema).getErrors().size());
    }

    @Test
    void comparesDecimalLimitsExactly() {
        schema.getColumns().get("price").setMin(new BigDecimal("0.10"));

        ValidationResult result = csvValidationService.validate(
                csv("email,price\na@a.com,0.10\nb@b.com,0.0999999999999999999"), schema);

        Assertions.assertEquals(1, result.getErrors().size());
        Assertions.assertEquals(2, result.getErrors().getFirst().getRow());
    }

    @Test
    void reportsASchemaColumnMissingFromTheCsv() {
        ValidationResult result = csvValidationService.validate(csv("email\na@a.com"), schema);

        ValidationError error = result.getErrors().getFirst();
        Assertions.assertEquals(1, result.getErrors().size());
        Assertions.assertEquals("price", error.getColumn());
        Assertions.assertEquals(0, error.getRow());
    }

    @Test
    void rejectsAnInvalidSchema() {
        MultipartFile file = csv("email,price\na@a.com,1");
        ColumnRule price = schema.getColumns().get("price");

        price.setType(null);
        Assertions.assertThrows(InvalidInputException.class, () -> csvValidationService.validate(file, schema));

        price.setType("date");
        Assertions.assertThrows(InvalidInputException.class, () -> csvValidationService.validate(file, schema));

        price.setType("number");
        price.setMax(new BigDecimal("-1"));
        Assertions.assertThrows(InvalidInputException.class, () -> csvValidationService.validate(file, schema));

        schema.getColumns().put("price", null);
        Assertions.assertThrows(InvalidInputException.class, () -> csvValidationService.validate(file, schema));
    }

    @Test
    void readsBackslashesAndQuotesAsDefinedByRfc4180() {
        // CSV content: C:\temp\ , "a\" and "say ""hi"", ok"
        MultipartFile file = csv("path,quoted,note\nC:\\temp\\,\"a\\\",\"say \"\"hi\"\", ok\"");

        Map<String, String> row = CsvParser.parse(file).getFirst();

        Assertions.assertEquals("C:\\temp\\", row.get("path"));
        Assertions.assertEquals("a\\", row.get("quoted"));
        Assertions.assertEquals("say \"hi\", ok", row.get("note"));
    }

    private static MultipartFile csv(String content) {
        return new MockMultipartFile("file", "test.csv", "text/csv", content.getBytes());
    }
}
