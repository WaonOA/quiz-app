package kz.iitu.quiz.api.word;

import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WordImportApiTest {

    @Autowired MockMvc mvc;

    @Test
    void aWrongFileIsRefusedWithAClearMessageAndGuestsMustSignIn() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.docx", null, "not a document".getBytes());
        mvc.perform(multipart("/api/v1/import/word").file(file)).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/v1/import/word").file(file)
                        .header("Authorization", ApiTestSupport.registerBearer(mvc, "STUDENT")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation.word.invalid"));
    }
}
