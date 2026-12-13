package org.example;

import org.example.domain.entity.PostEntity;
import org.example.domain.entity.TagsEntity;
import org.example.domain.repository.PostRepository;
import org.example.domain.repository.TagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.handler;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = Main.class, properties = {
        "spring.config.location=optional:classpath:/learner-post-isolated.properties",
        "spring.datasource.url=jdbc:h2:mem:learner-post-integration;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.open-in-view=false"
})
@ActiveProfiles("learner-post-isolated")
@AutoConfigureMockMvc
class PostIntegrationTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    PostRepository postRepository;
    @Autowired
    TagRepository tagRepository;

    @BeforeEach
    void clearData() {
        postRepository.deleteAll();
        tagRepository.deleteAll();
    }

    @Test
    void firstPageDefaultsToTenAndUsesStableIdOrder() throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            ids.add(savePost("제목 " + i, List.of("Java", "Spring")));
        }

        mockMvc.perform(get("/api/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.content", hasSize(10)))
                .andExpect(jsonPath("$.data.content[*].id", contains(ids.subList(0, 10).toArray())))
                .andExpect(jsonPath("$.data.content[0].tags", contains("Java", "Spring")))
                .andExpect(jsonPath("$.data.content[0].like").value(false))
                .andExpect(jsonPath("$.data.content[0].heart").doesNotExist())
                .andExpect(jsonPath("$.data.totalElements").value(12))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.number").value(0));

        mockMvc.perform(get("/api/list").param("page", "2").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].id", contains(ids.subList(10, 12).toArray())))
                .andExpect(jsonPath("$.data.number").value(1));
        mockMvc.perform(get("/api/list").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[*].id", contains(ids.subList(0, 2).toArray())));
    }

    @Test
    void emptyAndOutOfRangePagesRemainSuccessful() throws Exception {
        mockMvc.perform(get("/api/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(0)))
                .andExpect(jsonPath("$.data.totalElements").value(0));
        savePost("제목 하나", List.of());
        mockMvc.perform(get("/api/list").param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(0)))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void invalidPageAndSizeReturnBadRequest() throws Exception {
        for (String invalid : List.of("0", "-1", "abc", "2147483648")) {
            mockMvc.perform(get("/api/list").param("page", invalid))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/list").param("size", invalid))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void detailReturnsDtoWithStringTagsOutsidePersistenceContext() throws Exception {
        int id = savePost("상세 제목", List.of("Java", "Spring"));
        mockMvc.perform(get("/api/detail/{detailId}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.boardSlug").value("free"))
                .andExpect(jsonPath("$.data.title").value("상세 제목"))
                .andExpect(jsonPath("$.data.content").value("본문"))
                .andExpect(jsonPath("$.data.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.data.like").value(false))
                .andExpect(jsonPath("$.data.tags", contains("Java", "Spring")))
                .andExpect(jsonPath("$.data.tags[0].id").doesNotExist())
                .andExpect(jsonPath("$.data.heart").doesNotExist());
    }

    @Test
    void missingPostReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/detail/{detailId}", Integer.MAX_VALUE))
                .andExpect(handler().methodName("getDetail"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":2147483647}"))
                .andExpect(handler().methodName("changeHeart"))
                .andExpect(status().isNotFound());
    }

    @Test
    void malformedDetailIdsReturnBadRequest() throws Exception {
        for (String invalid : List.of("0", "-1", "abc", "2147483648")) {
            mockMvc.perform(get("/api/detail/{detailId}", invalid))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void heartTogglesTwiceAndPersistsForSubsequentReads() throws Exception {
        int id = savePost("토글 제목", List.of("Java"));
        int otherId = savePost("다른 제목", List.of());
        mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + id + ",\"isHeart\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.message").value("성공"))
                .andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(get("/api/detail/{detailId}", id))
                .andExpect(jsonPath("$.data.like").value(true));
        mockMvc.perform(get("/api/list"))
                .andExpect(jsonPath("$.data.content[0].like").value(true));
        org.assertj.core.api.Assertions.assertThat(postRepository.findById(id).orElseThrow().getLike()).isTrue();
        org.assertj.core.api.Assertions.assertThat(postRepository.findById(otherId).orElseThrow().getLike()).isFalse();

        mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + id + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/detail/{detailId}", id))
                .andExpect(jsonPath("$.data.like").value(false));
        mockMvc.perform(get("/api/list"))
                .andExpect(jsonPath("$.data.content[0].like").value(false));
        org.assertj.core.api.Assertions.assertThat(postRepository.findById(id).orElseThrow().getLike()).isFalse();
    }

    @Test
    void malformedHeartBodiesReturnBadRequestWithoutChangingPost() throws Exception {
        int id = savePost("유효 제목", List.of());
        for (String invalid : List.of("{}", "{\"id\":null}", "{\"id\":0}", "{\"id\":-1}",
                "{\"id\":\"abc\"}", "{\"id\":2147483648}", "null", "{")) {
            mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        org.assertj.core.api.Assertions.assertThat(postRepository.findById(id).orElseThrow().getLike()).isFalse();
    }

    @Test
    @Transactional
    void existingCreateAndListsContractsRemainAvailable() throws Exception {
        // 기존 목록의 태그 지연 로딩은 열린 영속성 컨텍스트에서 확인한다.
        mockMvc.perform(post("/api/posts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardSlug\":\"free\",\"title\":\"기존 생성 제목\",\"content\":\"본문\",\"tags\":[\"Java\"],\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        mockMvc.perform(get("/api/lists"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].title").value("기존 생성 제목"))
                .andExpect(jsonPath("$.data[0].tags", contains("Java")))
                .andExpect(jsonPath("$.data[0].like").value(false));
    }

    @Test
    void fractionalHeartIdCannotToggleTheTruncatedPost() throws Exception {
        int id = savePost("소수 ID 대상", List.of());
        var response = mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":" + id + ".9}")).andReturn().getResponse();

        org.junit.jupiter.api.Assertions.assertAll(
                () -> org.assertj.core.api.Assertions.assertThat(response.getStatus()).isEqualTo(400),
                () -> org.assertj.core.api.Assertions.assertThat(
                        postRepository.findById(id).orElseThrow().getLike()).isFalse());
    }

    @Test
    void nonIntegerHeartIdsCannotChangeStoredPosts() throws Exception {
        int id = savePost("잘못된 ID 대상", List.of());
        int otherId = savePost("다른 글", List.of());
        for (String invalid : List.of(id + ".0", id + "e0", id + "E+0", "1e100", "true", "false",
                "2147483648", "-2147483649", "9223372036854775808", "[]", "{}", "\"" + id + "\"")) {
            var response = mockMvc.perform(put("/api/changeHeart").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"id\":" + invalid + "}")).andReturn().getResponse();
            org.junit.jupiter.api.Assertions.assertAll(
                    () -> org.assertj.core.api.Assertions.assertThat(response.getStatus()).as(invalid).isEqualTo(400),
                    () -> org.assertj.core.api.Assertions.assertThat(
                            postRepository.findById(id).orElseThrow().getLike()).as(invalid).isFalse(),
                    () -> org.assertj.core.api.Assertions.assertThat(
                            postRepository.findById(otherId).orElseThrow().getLike()).as(invalid).isFalse(),
                    () -> org.assertj.core.api.Assertions.assertThat(postRepository.count()).isEqualTo(2));
        }
    }

    @Test
    void offsetsAboveJpaIntegerRangeReturnBadRequest() throws Exception {
        mockMvc.perform(get("/api/list").param("page", "2147483647").param("size", "10"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/list").param("page", "214748366").param("size", "10"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/list").param("page", "214748365").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(0)));
    }

    @Test
    void pageSizeRetainsSpringPageableMaximum() throws Exception {
        for (String size : List.of("2000", "2001", "2147483647")) {
            mockMvc.perform(get("/api/list").param("size", size))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.size").value(2000));
        }
    }

    private int savePost(String title, List<String> tags) {
        List<TagsEntity> tagEntities = tags.stream().map(TagsEntity::new).toList();
        tagRepository.saveAll(tagEntities);
        return postRepository.saveAndFlush(new PostEntity("free", title, "본문", tagEntities, "PUBLIC")).getId();
    }
}
