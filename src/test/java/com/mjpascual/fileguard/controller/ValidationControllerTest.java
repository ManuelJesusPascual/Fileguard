package com.mjpascual.fileguard.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ValidationControllerTest {

    private static final String SCHEMA = """
            {"columns": {"amount": {"required": true, "type": "number", "min": 0.01}}}""";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsTheValidationReport() throws Exception {
        validate("payments.csv", "amount\n10.50\n0.001", SCHEMA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.errors[0].row").value(2))
                .andExpect(jsonPath("$.errors[0].column").value("amount"));
    }

    @Test
    void rejectsAFileThatIsNotCsv() throws Exception {
        validate("payments.json", "[]", SCHEMA).andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void rejectsMalformedSchemaJson() throws Exception {
        validate("payments.csv", "amount\n1", "{")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void rejectsUnknownSchemaFields() throws Exception {
        validate("payments.csv", "amount\n1", """
                {"columns": {"amount": {"type": "number", "pattern": "x"}}}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unknown schema field: pattern"));
    }

    @Test
    void rejectsASchemaWithoutColumns() throws Exception {
        validate("payments.csv", "amount\n1", "{}").andExpect(status().isUnprocessableContent());
    }

    @Test
    void rejectsACsvThatCannotBeParsed() throws Exception {
        validate("payments.csv", "amount\n\"1", SCHEMA).andExpect(status().isUnprocessableContent());
        validate("payments.csv", "amount\n1,2", SCHEMA).andExpect(status().isUnprocessableContent());
        validate("payments.csv", "amount\n", SCHEMA).andExpect(status().isUnprocessableContent());
        validate("payments.csv", "", SCHEMA).andExpect(status().isUnprocessableContent());
    }

    @Test
    void rejectsARequestWithoutAFile() throws Exception {
        mockMvc.perform(multipart("/api/validate").file(part("schema", null, SCHEMA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsARequestThatIsNotMultipart() throws Exception {
        mockMvc.perform(post("/api/validate").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    private ResultActions validate(String fileName, String csv, String schema) throws Exception {
        return mockMvc.perform(multipart("/api/validate")
                .file(part("file", fileName, csv))
                .file(part("schema", null, schema)));
    }

    private static MockMultipartFile part(String name, String fileName, String content) {
        return new MockMultipartFile(name, fileName, null, content.getBytes());
    }
}
