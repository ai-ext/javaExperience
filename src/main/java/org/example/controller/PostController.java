package org.example.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.example.dto.ChangeHeartDto;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.example.domain.entity.PostEntity;
import org.example.dto.CommonResponseDto;
import org.example.dto.PostResponseDto;
import org.example.dto.PostCreateRequestDto;
import org.example.service.PostService;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@CrossOrigin("*")
@RestController
public class PostController {

    private final PostService postService;

    public PostController(PostService postService){

        this.postService=postService;
    }


    @PostMapping("/api/posts")
    public CommonResponseDto<Void> createPost(HttpServletRequest request, @RequestHeader(name="hi") @RequestBody PostCreateRequestDto params){


        if(params.title.length() <5){
            return new CommonResponseDto<>(401, "제목은 5글자 이상입니다.", null);
        }
        int status = 200;

        postService.createPost(params);

        return new CommonResponseDto<>(200, "success", null);
    }
    // TODO 여러건 조회
    @GetMapping("/api/lists")
    public CommonResponseDto<List<PostResponseDto>> getPosts(){

        List<PostEntity> posts = postService.getPosts();

        List<PostResponseDto> postResponseDtos = new ArrayList<>();
        for(int i=0; i<posts.size(); i++){
            postResponseDtos.add(new PostResponseDto(posts.get(i)));
        }
        return new CommonResponseDto<>(200, "성공", postResponseDtos);
    }

    @GetMapping("/api/list")
    public CommonResponseDto<Page<PostResponseDto>> getList(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "10") @Min(1) int size){
        return new CommonResponseDto<>(200, "성공", postService.getList(page, size));
    }

    @GetMapping("/api/detail/{detailId}")
    public CommonResponseDto<PostResponseDto> getDetail(@PathVariable @Positive int detailId){
        return new CommonResponseDto<>(200, "성공", postService.getDetail(detailId));
    }

    // 전역 처리기가 숫자 변환 원인까지 404로 바꾸므로 이 컨트롤러에서 먼저 처리한다.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<CommonResponseDto<Void>> handleTypeMismatch(){
        return ResponseEntity.badRequest()
                .body(new CommonResponseDto<>(400, "파라미터 형식이 잘못되었습니다.", null));
    }

    @PutMapping("/api/changeHeart")
    public CommonResponseDto<Void> changeHeart(@Valid @RequestBody ChangeHeartDto request){
        postService.changeHeart(request.getId());
        return new CommonResponseDto<>(200, "성공", null);
    }
}
