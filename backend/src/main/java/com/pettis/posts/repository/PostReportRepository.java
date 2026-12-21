// Reports about posts.
// Feature: Pet Posts.
package com.pettis.posts.repository;

import com.pettis.posts.model.PostReport;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Reports of pet posts, one per (post, reporter). */
public interface PostReportRepository extends JpaRepository<PostReport, Long> {

    @Query("select count(r) > 0 from PostReport r where r.post.id = :postId and r.reporter.id = :reporterId")
    boolean hasReported(@Param("postId") Long postId, @Param("reporterId") Long reporterId);

    @Query("select count(r) from PostReport r where r.post.id = :postId")
    long countForPost(@Param("postId") Long postId);

    /** Rows of [postId, reportCount] for a page of posts. */
    @Query("select r.post.id, count(r) from PostReport r where r.post.id in :postIds group by r.post.id")
    List<Object[]> countForPosts(@Param("postIds") Collection<Long> postIds);

    /** Which of these posts the viewer has reported. */
    @Query("select r.post.id from PostReport r where r.post.id in :postIds and r.reporter.id = :viewerId")
    List<Long> reportedAmong(@Param("postIds") Collection<Long> postIds, @Param("viewerId") Long viewerId);
}
