package com.nebula.blog.friendlink;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 友链仓储。
 *
 * @author nebula
 */
@Repository
public interface FriendLinkRepository extends JpaRepository<FriendLink, Long> {

    /**
     * 前台展示的友链：只取已展示状态，按 sort 升序。
     *
     * <p>前台不需要看到待审核/失联的友链 —— 那是后台的事。
     */
    List<FriendLink> findByStatusOrderBySortAsc(FriendLink.Status status);

    /**
     * 全部友链（后台管理列表），按 sort 升序。
     */
    List<FriendLink> findAllByOrderBySortAsc();

    /**
     * 按状态统计数量（后台头部统计卡用）。
     *
     * <p>一次 GROUP BY 查完，避免每个状态查一次。
     *
     * @return {@code [status, count]} 二元组列表
     */
    @Query("SELECT f.status, COUNT(f) FROM FriendLink f GROUP BY f.status")
    List<Object[]> countGroupByStatus();
}
