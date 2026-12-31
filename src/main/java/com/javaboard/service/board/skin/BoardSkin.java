package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.PostState;
import com.javaboard.dto.board.PostStateBadge;
import com.javaboard.dto.board.SellerGroup;
import com.javaboard.dto.board.RewardBox;
import com.javaboard.dto.board.RowBadge;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * One built-in look of a board's list (스킨), chosen per board by administrators. Each skin is a bean with a template
 * fragment; a new skin is one of these beans and its fragment, nothing else changes. Skins change how the list looks
 * and may keep values of their own per post ({@link #fields()}): permissions, points and every other rule stay the
 * same. Skins are code, never uploaded.
 */
public interface BoardSkin extends Skin {

    /** The fragment that draws the list body inside {@code board/list.html}, e.g. {@code board/skins/basic :: list}. */
    String listFragment();

    /** What the fragment needs besides the list (e.g. pictures); added to the page's model. */
    default Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        return Map.of();
    }

    /**
     * Each post's picture for a skin that lists pictures, by post id, as the site's address; the web list and the app
     * API both show them. Only posts the viewer may read, never a secret one. Empty for skins without pictures.
     */
    default Map<Long, String> pictures(Board board, ArticleListView list, BoardPermissions permissions) {
        return Map.of();
    }

    /**
     * The marks after posts' titles in the list (e.g. a Q&A question's reward), by post id; the web list and the app
     * API both show them.
     */
    default Map<Long, RowBadge> rowBadges(Board board, ArticleListView list) {
        return list.badges();
    }

    /**
     * {@link #rowBadges} from the posts a list is made of, by post id: made together with the rows and kept with them, so
     * the marks need no query. Uses only what the posts themselves say.
     */
    default Map<Long, RowBadge> badges(Board board, List<? extends ArticleHead> posts) {
        return Map.of();
    }

    /**
     * The list as it is kept for every visitor ({@code VisitorCache}): a skin whose list reads more than its rows adds it
     * here, so that a kept page asks nothing of the database. Who may see it is checked when it is shown.
     */
    default ArticleListView forVisitors(Board board, ArticleListView list) {
        return list;
    }

    /**
     * The name of a column at the right end of the basic list that has the {@link #rowBadges} in small boxes like
     * {@link #rewardBox} (what the posts pay), or {@code null}: they stand plain at the end of the title's column.
     */
    default String rewardColumn(Board board) {
        return null;
    }

    /**
     * Marks of posts that the web's list body draws in a column of its own (a question's answer state) and the app
     * shows as {@link #rowBadges}, by post id.
     */
    default Map<Long, RowBadge> columnBadges(Board board, ArticleListView list) {
        return Map.of();
    }

    /**
     * Whether posts have pages of their own (reading, the write and edit forms). A skin without them (한줄 게시판)
     * writes, edits and deletes posts in its list; links to a post open the list at it.
     */
    default boolean postPages() {
        return true;
    }

    /**
     * Whether the site may comment on members' posts by itself (the comment bot): not where posts have no page to show
     * the comment on, nor where another member's comment decides something (a Q&A question's reward and deletion).
     */
    default boolean siteComments() {
        return postPages();
    }

    /**
     * Whether posts are answered with posts of their own (답글): not where an answer has to be a comment (a Q&A question's,
     * which its author chooses). Without them nobody has the 답글 permission, on the web and in the app.
     */
    default boolean replyPosts() {
        return true;
    }

    /**
     * The names of the {@link #fields()} that take the writer's points (a question's reward): an AI app writing for a
     * member may not fill them in ({@code service/mcp/tool/WritePostTool}).
     */
    default Set<String> pointFields() {
        return Set.of();
    }

    /**
     * The path segment of this skin's own write page ({@code /boards/<code>/<segment>}, e.g. a 상담 문의 board's form
     * that visitors use too), linked from the list in place of the usual post form; the usual write, reply and edit
     * pages are not there. {@code null} for the usual forms.
     */
    default String writeForm() {
        return null;
    }

    /** Whether the usual write, reply and edit pages are there: a skin with post pages and no write page of its own. */
    default boolean usesPostForm() {
        return postPages() && writeForm() == null;
    }

    /** Where the list's 글쓰기 link goes on a board of this skin ({@code base} is the board's path), or {@code null}. */
    default String writePath(String base) {
        if (writeForm() != null) {
            return base + "/" + writeForm();
        }
        return postPages() ? base + "/write" : null;
    }

    /**
     * Where a board's managers see its posts waiting for an answer ({@code base} is the board's path), for a skin whose
     * posts are questions to them; the admin dashboard counts these. {@code null} for the other skins.
     */
    default String waitingPath(String base) {
        return null;
    }

    /** Refuses (400) board settings this skin cannot run with; called before a board is saved. */
    default void requireSettings(BoardSettings settings) {
    }

    /**
     * The name shown for a post without an account behind it (a visitor's 상담 문의), hidden in part since it is someone's
     * own; {@code null} for none.
     */
    default String guestName(ArticleHead article) {
        return null;
    }

    /**
     * The values this skin keeps for each post (e.g. a price), each in a spare column of the post, shown on the post
     * form and the post page and checked by the server ({@link SkinFields}). A skin that needs a value uses these
     * columns first and adds a column only for what they cannot hold (docs/FEATURES.md "Skin fields"). Empty for none.
     */
    default List<SkinField> fields() {
        return List.of();
    }

    /**
     * The fields the post form of this board shows and the server checks; {@link #fields()} unless the skin leaves
     * some out or narrows them for the board (a Q&A board's reward only while points are on, within the board's
     * settings). Always among {@link #fields()}.
     */
    default List<SkinField> fields(Board board) {
        return fields();
    }

    /**
     * The fields of a post that starts a thread ({@code firstPost}) or of a reply under one: {@link #fields(Board)}
     * unless the skin keeps a value only on the first post (a Q&A question's reward, not its answers).
     */
    default List<SkinField> fields(Board board, boolean firstPost) {
        return fields(board);
    }

    /**
     * The settings this skin keeps per board ({@code boards.skin_options}), set by administrators in the board's 스킨
     * 설정 dialog and read with {@link SkinOptionValues#read}; a skin needing a per-board value declares it here rather
     * than adding a board column. Empty for none (the dialog's button is not shown).
     */
    default List<SkinOption> options() {
        return List.of();
    }

    /** This board's values of {@link #options()}. */
    default SkinOptionValues optionValues(Board board) {
        return SkinOptionValues.read(options(), board.getSkinOptions());
    }

    /** What {@link #commentFragment()} needs on a post's page (e.g. a question's state); added to the page's model. */
    default Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        return Map.of();
    }

    /**
     * Whether this skin has {@link #postExtras} of its own: a post's page reads the whole post (its text included) for
     * it only then, so pages of the other skins can come from the visitors' copy without reading the post.
     */
    default boolean hasPostExtras() {
        try {
            return getClass().getMethod("postExtras", Board.class, Article.class, Long.class).getDeclaringClass()
                    != BoardSkin.class;
        } catch (NoSuchMethodException impossible) {
            return true;
        }
    }

    /**
     * What {@link #commentFragment()} needs on a post's page for the board's managers alone (e.g. under which comment a
     * question's 답변 완료로 stands); added to the web page's model, never sent to the app, which has no managers' buttons.
     */
    default Map<String, Object> managerExtras(Board board, ArticleHead article) {
        return Map.of();
    }

    /**
     * A fragment shown on a post's page under its header (e.g. a trade's status and buttons), with the model of
     * {@link #postExtras}, {@code board}, {@code article} and {@code permissions}; {@code null} for none.
     */
    default String postFragment() {
        return null;
    }

    /**
     * What this post pays (a question's reward), in a small box at the right end of its title on the post's page. It
     * stands for the lines of the post's values ({@link #fields()}) under the title, which are then not shown; empty for
     * those lines.
     */
    default Optional<RewardBox> rewardBox(Board board, ArticleHead article) {
        return Optional.empty();
    }

    /**
     * Whether someone besides its author and board managers sees this secret post, or this post while its
     * {@link #closedNotice} is set (e.g. who commented on a closed trade or job): checked wherever such a post is
     * opened ({@code SecretReaders}). {@code viewerId} is never null.
     */
    default boolean showsSecretTo(ArticleHead article, Long viewerId) {
        return false;
    }

    /**
     * What everyone else sees instead of this post's content while it is closed to them (e.g. 마감된 공고입니다.):
     * only its author, board managers and those {@link #showsSecretTo} open it; {@code null} while it is open.
     */
    default String closedNotice(ArticleHead article) {
        return null;
    }

    /**
     * The posts {@link #closedNotice} leaves open, as a query, so a search does not find a closed post by the text it no
     * longer shows ({@code SecretReaders.searchable}); empty for a skin that closes none.
     */
    default Optional<Specification<Article>> openPosts() {
        return Optional.empty();
    }

    /**
     * The states this skin's posts are in, the one of posts still open first: the board's list offers "<label>만" for
     * the first, and a member's own posts are narrowed to any of them. Empty for a skin without states.
     */
    default List<PostState> states() {
        return List.of();
    }

    /** What stands beside "AI 답 보기" over a searched list, before and after it is asked ({@code service/answer}). */
    default AnswerNotes answerNotes() {
        return AnswerNotes.ANY;
    }

    /** One of {@link #states()} by key; empty for none or another. */
    default Optional<PostState> state(String key) {
        return states().stream().filter(state -> state.key().equals(key)).findFirst();
    }

    /**
     * The member group that sells on this board: its list offers "일반판매", which leaves their posts out; {@code null}
     * for none.
     */
    default SellerGroup sellerGroup(Board board) {
        return null;
    }

    /** Whether boards with this skin may have a {@link #sellerGroup}: asked before a board's settings are read. */
    default boolean hasSellers() {
        return false;
    }

    /** The post's state as its author's list of posts (내 글) shows it; {@code null} for a skin without states. */
    default PostStateBadge stateBadge(ArticleHead article) {
        return null;
    }

    /**
     * Which of these posts of the board their author may put up again as a new post now (다시 올리기, the page
     * {@code /boards/<code>/<id>/relist}); none for a skin without it.
     */
    default Set<Long> relistable(Board board, List<? extends ArticleHead> posts) {
        return Set.of();
    }

    /**
     * What someone who may not open this secret post reads instead of "비밀글입니다.", when the skin made it secret
     * because it is over (e.g. a closed trade); {@code null} for the usual words.
     */
    default String endedNotice(ArticleHead article) {
        return null;
    }

    /** Whether a message written from a name on a post of this skin starts with the post's title (asking about it). */
    default boolean messagesNamePost() {
        return false;
    }

    /**
     * Whether names on this skin's boards show the nickname beside a nickname icon, not the icon alone: icons can be
     * copied, nicknames cannot, so where members trade nobody passes for another (user decision 2026-12-27).
     */
    default boolean namesBesideIcons() {
        return false;
    }

    /** The skin fields a new post's form starts with, by field name (e.g. a closing date weeks ahead). */
    default Map<String, String> startingExtras(Board board) {
        return Map.of();
    }

    /**
     * A fragment drawn under each comment on a post's page (the managers' 답변 완료로), with {@code comment}
     * (CommentView) and {@code postUrl}; {@code null} for none.
     */
    default String commentFragment() {
        return null;
    }

    /**
     * A fragment before the icons (답글, 신고) at the right of each comment's name and time (a Q&A board's 채택 and its stamp), with the
     * same as {@link #commentFragment()}; {@code null} for none.
     */
    default String commentActionFragment() {
        return null;
    }

    /**
     * The comment shown once more under the post's text (a question's chosen answer), by {@link #pickedCommentFragment()};
     * {@code null} for none. It stays among the comments.
     */
    default Long pickedComment(ArticleHead article) {
        return null;
    }

    /** Draws {@link #pickedComment}, with {@code pickedComment} (CommentView) and {@code postUrl}. */
    default String pickedCommentFragment() {
        return null;
    }

    /**
     * Board dialog fields set when administrators pick this skin, as {@code name=value} pairs separated by spaces
     * (e.g. {@code listScope=OWN useReport=false}); they can still change them before saving. Empty for none.
     */
    default String suggestedSettings() {
        return "";
    }
}
