package com.javaboard.dto.app;

import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.dto.board.PostNotice;
import com.javaboard.dto.board.PostState;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.service.board.skin.SkinField;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** A board and what the app user may do there (which buttons to show). */
@Schema(description = "게시판 정보와 내 권한")
public record AppBoardView(BoardSummary board, BoardPermissions permissions, boolean postForm,
                           @Schema(description = "게시판 스킨: basic, gallery, qna, market, jobs, oneline 등. oneline은 글 화면 없이 "
                                   + "목록에서 한 줄씩 씀(POST /api/v1/boards/{code}/lines)", example = "market") String skin,
                           @Schema(description = "글쓰기 때 스킨이 받는 칸(글쓰기 요청의 extras에 name으로 넣음). 없으면 빈 목록")
                           List<Field> fields,
                           @Schema(description = "카테고리(글 목록의 category로 고름, 글의 categoryId). 안 쓰는 게시판은 빈 목록")
                           List<CategoryView> categories,
                           @Schema(description = "목록에 \"사진 글만\" 단추를 둠(글 목록의 photos=true)") boolean photoFilter,
                           @Schema(description = "새 글(답글 아님)의 본문에 미리 넣을 글쓰기 양식(글자만, 꾸민 양식은 편집기 값의 doc). 없으면 빈 글자. "
                                   + "양식 그대로 올리면 409(칸 content)") String writeTemplate,
                           @Schema(description = "웹편집기로 쓰는 게시판(GET /api/v1/boards/{code}/editor, 화면 /app/editor)") boolean editor,
                           @Schema(description = "글쓰기·답글·수정 화면 맨 위에 보일 게시판 안내문(글 상세의 postNotice와 같음). "
                                   + "쓰지 않거나 이 게시판의 글을 읽을 수도 쓸 수도 없으면 null")
                           PostNotice postNotice,
                           @Schema(description = "목록에 \"<label>만\" 단추를 둠(글 목록의 state=key). 중고장터의 판매중, 없으면 null") PostState openState,
                           @Schema(description = "목록에 \"일반판매\" 단추를 둠(글 목록의 general=true, 판매자 그룹이 아닌 회원의 글만)") boolean sellerFilter,
                           @Schema(description = "회원이 켜 둔 목록의 체크 버튼. 처음 목록을 이대로 부름(비회원은 모두 꺼짐)") ListChoice listChoice,
                           @Schema(description = "글 하나에 붙일 수 있는 첨부 파일 수. 첨부를 쓰지 않는 게시판은 0", example = "5") int maxFiles,
                           @Schema(description = "비회원의 목록에도 글쓰기 단추를 두고, 누르면 로그인한 뒤 쓰게 함. 로그인했으면 false") boolean signInToWrite,
                           @Schema(description = "새 글에 홀로 있는 링크에 AI 요약이 붙는 게시판이면 요약하지 않는 사이트(동영상 사이트 포함)의 목록. "
                                   + "글쓰기 화면이 요약이 언제 나오는지 알릴 때 씀. 요약이 붙지 않으면 null") List<String> noSummarySites) {

    /** What a new post takes: the category first when the board uses them, then the skin's fields. */
    public static List<Field> fields(Optional<CategoryField> category, List<SkinField> skin) {
        return Stream.concat(category.map(Field::of).stream(), skin.stream().map(Field::of)).toList();
    }

    /** A value the board's skin takes with a new post (a market price, a job's closing date). */
    public record Field(String name, String label, @Schema(description = "TEXT, NUMBER, DATE(yyyy-MM-dd)") ExtraColumn.Kind kind,
                        boolean required, int maxLength, List<String> choices, long min, long max, String example,
                        @Schema(description = "숫자 칸 바로 뒤에 보일 단위(P). 없으면 null", example = "P") String unit,
                        @Schema(description = "칸 옆 물음표를 누르면 보일 설명(줄바꿈으로 나눔). 없으면 null") String note) {
        static Field of(CategoryField field) {
            return new Field(field.name(), field.label(), field.kind(), field.required(), field.maxLength(), field.choices(), 0, 0, null,
                    field.unit(), field.note());
        }

        public static Field of(SkinField field) {
            return new Field(field.name(), field.label(), field.column().kind(), field.required(), field.maxLength(),
                    field.choices(), field.min(), field.max(), field.example(), field.unit(), field.note());
        }
    }
}
