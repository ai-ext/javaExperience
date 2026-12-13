package org.example.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public class ChangeHeartDto {

    @NotNull
    @Positive
    @JsonDeserialize(using = IntegerIdDeserializer.class)
    public Integer id;

    public Integer getId(){
        return this.id;
    }

    public static class IntegerIdDeserializer extends ValueDeserializer<Integer> {

        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context){
            // 소수 절삭이나 문자열 변환으로 다른 글을 변경하지 않도록 정수 토큰만 허용한다.
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "id는 정수여야 합니다.");
            }
            return parser.getIntValue();
        }
    }
}
