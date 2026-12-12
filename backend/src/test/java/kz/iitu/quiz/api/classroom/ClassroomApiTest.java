package kz.iitu.quiz.api.classroom;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClassroomApiTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    String teacher;
    String student;
    int classId;
    String code;
    int quizId;

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        return mvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.replace('\'', '"')));
    }

    private ResultActions read(String path, String token) throws Exception {
        return mvc.perform(get(path).header("Authorization", token));
    }

    private static String body(ResultActions actions) throws Exception {
        return actions.andReturn().getResponse().getContentAsString();
    }

    private ResultActions assign(LocalDateTime opens, LocalDateTime due) throws Exception {
        return send(post("/api/v1/classes/" + classId + "/assignments"), teacher,
                "{'quizId':" + quizId + ",'opensAt':'" + opens + "','dueAt':'" + due + "'}");
    }

    @BeforeEach
    void aClassWithOneStudentAndAPrivateQuiz() throws Exception {
        teacher = ApiTestSupport.registerBearer(mvc, "TEACHER");
        student = ApiTestSupport.registerBearer(mvc, "STUDENT");
        classId = JsonPath.read(body(send(post("/api/v1/classes"), teacher, "{'name':' SE-2301 '}")
                .andExpect(status().isCreated())), "$.id");
        code = JsonPath.read(body(read("/api/v1/classes", teacher)), "$[0].joinCode");
        send(post("/api/v1/classes/join"), student, "{'code':'" + code + "'}").andExpect(status().isNoContent());

        int category = JsonPath.read(body(read("/api/v1/categories", teacher)), "$[0].id");
        String quiz = ("{'title':'Homework','description':'d','categoryId':" + category + ",'publicQuiz':false,"
                + "'questions':[{'type':'SINGLE_CHOICE','text':'Pick A','timeLimitSeconds':30,'correctIndex':0,"
                + "'options':[{'text':'A'},{'text':'B'}]}]}").replace('\'', '"');
        quizId = JsonPath.read(body(mvc.perform(multipart("/api/v1/quizzes").file(new MockMultipartFile("quiz", "",
                        MediaType.APPLICATION_JSON_VALUE, quiz.getBytes())).param("publish", "true")
                .header("Authorization", teacher)).andExpect(status().isOk())), "$.id");
    }

    @Test
    void anAssignedPrivateQuizIsTakenWithoutItsCodeAndTheTeacherSeesTheResult() throws Exception {
        read("/api/v1/quizzes/" + quizId + "/take", student).andExpect(status().isForbidden());
        assign(LocalDateTime.now().minusMinutes(1), LocalDateTime.now().plusDays(1)).andExpect(status().isCreated());

        read("/api/v1/assignments", student)
                .andExpect(jsonPath("$[0].quizTitle").value("Homework"))
                .andExpect(jsonPath("$[0].classroomName").value("SE-2301"))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
        String take = body(read("/api/v1/quizzes/" + quizId + "/take", student).andExpect(status().isOk()));
        send(post("/api/v1/quizzes/" + quizId + "/take"), student, "{'attemptId':"
                + JsonPath.read(take, "$.question.attemptId") + ",'questionId':" + JsonPath.read(take, "$.question.questionId")
                + ",'optionIds':[" + JsonPath.read(take, "$.question.options[0].id") + "]}").andExpect(status().isOk());

        read("/api/v1/assignments", student)
                .andExpect(jsonPath("$[0].status").value("DONE"))
                .andExpect(jsonPath("$[0].open").value(true))
                .andExpect(jsonPath("$[0].scorePercent").value(100));
        read("/api/v1/classes/" + classId, teacher)
                .andExpect(jsonPath("$.name").value("SE-2301"))
                .andExpect(jsonPath("$.students.length()").value(1))
                .andExpect(jsonPath("$.assignments[0].results[0].scorePercent").value(100));
    }

    @Test
    void beforeAndAfterThePeriodThePrivateQuizStaysClosed() throws Exception {
        assign(LocalDateTime.now().plusHours(1), LocalDateTime.now().plusDays(1)).andExpect(status().isCreated());
        read("/api/v1/assignments", student).andExpect(jsonPath("$[0].status").value("UPCOMING"));
        read("/api/v1/quizzes/" + quizId + "/take", student).andExpect(status().isForbidden());

        jdbc.update("update assignments set opens_at = ?, due_at = ? where quiz_id = ?",
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1), quizId);
        read("/api/v1/assignments", student).andExpect(jsonPath("$[0].status").value("MISSED"));
        read("/api/v1/quizzes/" + quizId + "/take", student).andExpect(status().isForbidden());
    }

    @Test
    void theDeadlineMustBeAheadAndAfterTheOpening() throws Exception {
        assign(LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("dueAt"))
                .andExpect(jsonPath("$.fieldErrors[0].code").value("validation.assignment.period"));
        send(post("/api/v1/classes/" + classId + "/assignments"), teacher, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void onlyTheOwnerManagesAClass() throws Exception {
        String other = ApiTestSupport.registerBearer(mvc, "TEACHER");
        read("/api/v1/classes/" + classId, other).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("error.class.notYours"));
        mvc.perform(delete("/api/v1/classes/" + classId).header("Authorization", other)).andExpect(status().isForbidden());
        read("/api/v1/classes/" + classId, student).andExpect(status().isForbidden());
        send(post("/api/v1/classes"), student, "{'name':'x'}").andExpect(status().isForbidden());
        read("/api/v1/classes", student).andExpect(jsonPath("$[0].name").value("SE-2301"))
                .andExpect(jsonPath("$[0].joinCode").doesNotExist());
    }

    @Test
    void joiningTwiceIsHarmlessAndLeavingAndDeletingWork() throws Exception {
        send(post("/api/v1/classes/join"), student, "{'code':'" + code + "'}").andExpect(status().isNoContent());
        read("/api/v1/classes", teacher).andExpect(jsonPath("$[0].studentCount").value(1));
        assign(LocalDateTime.now().minusMinutes(1), LocalDateTime.now().plusDays(1)).andExpect(status().isCreated());
        mvc.perform(delete("/api/v1/classes/" + classId + "/membership").header("Authorization", student))
                .andExpect(status().isNoContent());
        read("/api/v1/assignments", student).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/v1/quizzes/" + quizId).header("Authorization", teacher))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/classes/" + classId).header("Authorization", teacher))
                .andExpect(status().isNoContent());
        read("/api/v1/classes", teacher).andExpect(jsonPath("$.length()").value(0));
    }
}
