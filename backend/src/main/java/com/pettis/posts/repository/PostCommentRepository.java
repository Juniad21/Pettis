// Comments on posts.
// Feature: Pet Posts.
package com.pettis.posts.repository;

import com.pettis.posts.model.PostComment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Comments on pet posts. Every read fetches the author (open-in-view is off). */
public interface PostCommentRepository extends JpaRepository<PostComment, Long> {

    /** Comments of one post, oldest first (removed ones included, shown as "[removed]"). */
    @Query(value = "select c from PostComment c join fetch c.author where c.post.id = :postId"
            + " order by c.createdAt asc, c.id asc",
            countQuery = "select count(c) from PostComment c where c.post.id = :postId")
    Page<PostComment> findForPost(@Param("postId") Long postId, Pageable pageable);

    /** One comment with its author, its post and the post's author. */
    @Query("select c from PostComment c join fetch c.author join fetch c.post p join fetch p.author where c.id = :id")
    Optional<PostComment> findDetail(@Param("id") Long id);

    /** Rows of [postId, commentCount] for a page of posts; removed comments are not counted. */
    @Query("select c.post.id, count(c) from PostComment c where c.post.id in :postIds and c.deleted = false"
            + " group by c.post.id")
    List<Object[]> countForPosts(@Param("postIds") Collection<Long> postIds);
}
