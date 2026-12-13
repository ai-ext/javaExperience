package org.example.service;

import org.springframework.transaction.annotation.Transactional;
import org.example.domain.entity.PostEntity;
import org.example.domain.entity.TagsEntity;
import org.example.domain.repository.PostRepository;
import org.example.domain.repository.TagRepository;
import org.example.dto.PostCreateRequestDto;
import org.example.dto.PostResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class PostService {

    private final PostRepository postRepository;
private final TagRepository tagRepository;

    public PostService(PostRepository postRepository, TagRepository tagRepository){
        this.postRepository=postRepository;
        this.tagRepository=tagRepository;
    }

    @Transactional
    public String createPost(PostCreateRequestDto requestDto){

        List<TagsEntity> tagsEntities = new ArrayList<>();
        for(int i = 0; i < requestDto.getTags().size(); i++){
            tagsEntities.add(new TagsEntity(requestDto.getTags().get(i)));
        }
        PostEntity postEntity  = new PostEntity(requestDto.getBoardSlug(), requestDto.getTitle(), requestDto.getContent(), tagsEntities, requestDto.getVisibility());

        tagRepository.saveAll(tagsEntities);
        postRepository.save(postEntity);

        return "success";
    }

    @Transactional(readOnly = true)
    public Page<PostResponseDto> getList(int page, int size){
        // 원격 Pageable의 기본 상한을 유지하고 JPA의 int offset 범위를 먼저 확인한다.
        int pageSize = Math.min(size, 2000);
        long offset = (long) (page - 1) * pageSize;
        if (offset > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 범위가 너무 큽니다.");
        }
        PageRequest pageRequest = PageRequest.of(page - 1, pageSize, Sort.by("id").ascending());
        return postRepository.findAll(pageRequest).map(PostResponseDto::new);
    }

    @Transactional(readOnly = true)
    public PostResponseDto getDetail(int detailId){
        return new PostResponseDto(findPost(detailId));
    }

    @Transactional
    public void changeHeart(int id){
        findPost(id).toggleHeart();
    }

    private PostEntity findPost(int id){
        return postRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다."));
    }

//    @Transactional
    public List<PostEntity> getPosts(){
        List<PostEntity> posts = postRepository.findAll();
        return posts;
    }
}
