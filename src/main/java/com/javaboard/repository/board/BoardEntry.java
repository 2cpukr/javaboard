package com.javaboard.repository.board;

import com.javaboard.domain.board.ListScope;

/**
 * What menus and permission lookups need of a board, without its settings (see {@code BoardDirectory}).
 *
 * @param open whether the board and its group are both active
 * @param mcpOpen whether AI apps may read it through the MCP connector
 * @param mcpWritable whether AI apps may also write there for a member; only where they may read
 * @param reports whether its posts and comments may be reported
 * @param skin the list skin's id
 * @param collection whether members may put their posts here in their 내 글 모음
 * @param listsRecommends whether its list shows each post's recommendations (추천)
 * @param scraps whether members may scrap (스크랩) its posts
 * @param findsAds whether an AI looks for advertisements among its new posts
 */
public record BoardEntry(Long id, String code, String name, ListScope listScope, boolean open, Long groupId,
                         String groupName, boolean mcpOpen, boolean mcpWritable, boolean reports, String skin,
                         boolean collection, boolean listsRecommends, boolean scraps, boolean findsAds) {

    public BoardEntry(Long id, String code, String name, ListScope listScope, Boolean active, Long groupId,
                      String groupName, Boolean groupActive, Boolean mcpOpen, Boolean mcpWritable, Boolean reports,
                      String skin, Boolean collection, Boolean recommend, Boolean votesInList, Boolean scraps,
                      Boolean findAds) {
        this(id, code, name, listScope, Boolean.TRUE.equals(active) && Boolean.TRUE.equals(groupActive), groupId,
                groupName, !Boolean.FALSE.equals(mcpOpen), !Boolean.FALSE.equals(mcpOpen) && Boolean.TRUE.equals(mcpWritable),
                Boolean.TRUE.equals(reports), skin, Boolean.TRUE.equals(collection),
                Boolean.TRUE.equals(recommend) && Boolean.TRUE.equals(votesInList),
                Boolean.TRUE.equals(scraps), Boolean.TRUE.equals(findAds));
    }
}
