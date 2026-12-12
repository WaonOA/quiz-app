package kz.iitu.quiz.api.cardset;

import com.jayway.jsonpath.JsonPath;
import kz.iitu.quiz.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CardSetApiTest {

    private static final Map<String, String> TERMS = Map.of("кот", "cat", "пёс", "dog", "бык", "ox");

    @Autowired MockMvc mvc;

    private String owner;
    private String other;

    @BeforeEach
    void users() throws Exception {
        owner = ApiTestSupport.registerBearer(mvc, "STUDENT");
        other = ApiTestSupport.registerBearer(mvc, "TEACHER");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        return mvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.replace('\'', '"')));
    }

    private ResultActions read(String path, String token) throws Exception {
        return mvc.perform(get(path).header("Authorization", token));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String set(boolean shared, String... cards) {
        return "{'title':' Animals ','description':'','shared':" + shared + ",'cards':[" + String.join(",", cards) + "]}";
    }

    private static String card(Object id, String term, String definition) {
        return "{'id':" + id + ",'term':'" + term + "','definition':'" + definition + "'}";
    }

    private String create(boolean shared, String... cards) throws Exception {
        return "/api/v1/card-sets/" + JsonPath.<Integer>read(body(send(post("/api/v1/card-sets"), owner, set(shared, cards))
                .andExpect(status().isCreated())), "$.id");
    }

    private String animals(boolean shared) throws Exception {
        return create(shared, card(null, "cat", "кот"), card(null, "dog", "пёс"), card(null, "ox", "бык"));
    }

    private ResultActions answer(String path, String token, int cardId, String answer) throws Exception {
        return send(post(path + "/learn"), token, "{'cardId':" + cardId + ",'answer':'" + answer + "'}");
    }

    @Test
    void aCardIsFirstChosenThenTypedAndThenItIsLearned() throws Exception {
        String path = animals(false);
        List<Integer> asked = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String q = body(read(path + "/learn", owner).andExpect(status().isOk()));
            int cardId = JsonPath.read(q, "$.question.cardId");
            String term = TERMS.get(JsonPath.<String>read(q, "$.question.definition"));
            List<String> options = JsonPath.read(q, "$.question.options");
            if (i < 3) {
                assertThat(options).containsExactlyInAnyOrder("cat", "dog", "ox");
            } else {
                assertThat(options).isEmpty();
                assertThat(q).doesNotContain(term);
            }
            asked.add(cardId);
            answer(path, owner, cardId, " " + term.toUpperCase() + " ").andExpect(status().isOk())
                    .andExpect(jsonPath("$.correct").value(true)).andExpect(jsonPath("$.learned").value(i >= 3));
            answer(path, owner, cardId, term).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("error.cardSet.notCurrent"));
        }
        assertThat(asked.subList(0, 3)).doesNotHaveDuplicates().isEqualTo(asked.subList(3, 6));
        read(path + "/learn", owner).andExpect(jsonPath("$.learned").value(3)).andExpect(jsonPath("$.question").isEmpty());
        read("/api/v1/card-sets", owner).andExpect(jsonPath("$[0].learnedCount").value(3))
                .andExpect(jsonPath("$[0].cardCount").value(3)).andExpect(jsonPath("$[0].title").value("Animals"));

        mvc.perform(delete(path + "/learn").header("Authorization", owner)).andExpect(status().isNoContent());
        read(path + "/learn", owner).andExpect(jsonPath("$.learned").value(0));
    }

    @Test
    void aWrongAnswerShowsTheTermAndTheCardStartsOver() throws Exception {
        String path = create(false, card(null, "cat", "кот")); // nothing to choose from: typed at once
        String q = body(read(path + "/learn", owner).andExpect(jsonPath("$.question.options").isEmpty()));
        int cardId = JsonPath.read(q, "$.question.cardId");
        answer(path, owner, cardId, "cat").andExpect(jsonPath("$.correct").value(true));
        read(path + "/learn", owner).andExpect(jsonPath("$.recognized").value(1));
        answer(path, owner, cardId, "").andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.term").value("cat"));
        read(path + "/learn", owner).andExpect(jsonPath("$.recognized").value(0));
    }

    @Test
    void cardsWithOneDefinitionAcceptEitherTermAndAreNotOfferedTogether() throws Exception {
        String path = create(false, card(null, "big", "большой"), card(null, "large", "Большой"), card(null, "ox", "бык"));
        String q = body(read(path + "/learn", owner));
        assertThat(JsonPath.<List<String>>read(q, "$.question.options")).containsExactlyInAnyOrder("big", "ox");
        answer(path, owner, JsonPath.read(q, "$.question.cardId"), "large").andExpect(jsonPath("$.correct").value(true));
    }

    @Test
    void editingKeepsTheProgressOfTheCardsThatStay() throws Exception {
        String path = animals(false);
        for (int i = 0; i < 6; i++) {
            String q = body(read(path + "/learn", owner));
            answer(path, owner, JsonPath.read(q, "$.question.cardId"),
                    TERMS.get(JsonPath.<String>read(q, "$.question.definition")));
        }
        List<Integer> ids = JsonPath.read(body(read(path, owner)), "$.cards[*].id");
        send(put(path), owner, set(false, card(null, "owl", "сова"), card(ids.get(1), "a dog", "пёс")))
                .andExpect(status().isNoContent());
        read(path, owner).andExpect(jsonPath("$.cards.length()").value(2))
                .andExpect(jsonPath("$.cards[0].term").value("owl")).andExpect(jsonPath("$.cards[0].learned").value(false))
                .andExpect(jsonPath("$.cards[1].term").value("a dog")).andExpect(jsonPath("$.cards[1].learned").value(true));
        mvc.perform(delete(path).header("Authorization", owner)).andExpect(status().isNoContent());
        read(path, owner).andExpect(status().isNotFound());
    }

    @Test
    void othersLearnOnlyASharedSetAndNeverChangeIt() throws Exception {
        String path = animals(false);
        read(path, other).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("error.cardSet.private"));
        read(path + "/learn", other).andExpect(status().isForbidden());

        List<Integer> ids = JsonPath.read(body(read(path, owner)), "$.cards[*].id");
        send(put(path), owner, set(true, card(ids.get(0), "cat", "кот"), card(ids.get(1), "dog", "пёс")));
        read(path, other).andExpect(status().isOk()).andExpect(jsonPath("$.mine").value(false));
        send(put(path), other, set(true, card(null, "x", "y"))).andExpect(status().isForbidden());
        mvc.perform(delete(path).header("Authorization", other)).andExpect(status().isForbidden());

        read("/api/v1/card-sets", other).andExpect(jsonPath("$.length()").value(0));
        answer(path, other, ids.get(0), "cat").andExpect(status().isOk());
        read("/api/v1/card-sets", other).andExpect(jsonPath("$[0].mine").value(false));
        read(path + "/learn", owner).andExpect(jsonPath("$.recognized").value(0)); // everyone has their own progress
    }

    @Test
    void theCatalogShowsPublicSetsOfEveryoneAndFindsThemByText() throws Exception {
        String word = "Zebra" + UUID.randomUUID().toString().substring(0, 8);
        for (String shared : List.of("true", "true", "false")) {
            send(post("/api/v1/card-sets"), owner, "{'title':'" + word + "','description':'','shared':" + shared
                    + ",'cards':[" + card(null, "cat", "кот") + "]}").andExpect(status().isCreated());
        }
        String catalog = "/api/v1/card-sets/catalog?q=" + word.toLowerCase();
        read(catalog, other).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].title").value(word)).andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.items[0].cardCount").value(1)).andExpect(jsonPath("$.items[0].cards").isEmpty());
        read(catalog, owner).andExpect(jsonPath("$.items[0].mine").value(true));
        read(catalog + "&page=1&size=1", other).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.totalPages").value(2));
        read("/api/v1/card-sets/catalog?q=no" + word, other).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get(catalog)).andExpect(status().isUnauthorized());
    }

    @Test
    void emptyTitlesAndCardsAreRefusedWithTheirPlace() throws Exception {
        send(post("/api/v1/card-sets"), owner, "{'title':'','shared':false,'cards':[]}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'title')].code").value("validation.cardSet.title"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'cards')].code").value("validation.cardSet.cards"));
        send(post("/api/v1/card-sets"), owner, set(false, card(null, "cat", "кот"), card(null, "dog", " ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("cards[1].definition"));
    }
}
