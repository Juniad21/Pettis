// Saved posts.
// Feature: Pet Posts.
package com.pettis.posts.repository;

import com.pettis.posts.model.PostSave;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Bookmarks ("Saved") of pet posts. */
public interface PostSaveRepository extends JpaRepository<PostSave, Long> {

    @Query("select s from PostSave s where s.post.id = :postId and s.user.id = :userId")
    Optional<PostSave> findOne(@Param("postId") Long postId, @Param("userId") Long userId);

    /** Which of these posts the viewer saved, in one query. */
    @Query("select s.post.id from PostSave s where s.post.id in :postIds and s.user.id = :viewerId")
    List<Long> savedAmong(@Param("postIds") Collection<Long> postIds, @Param("viewerId") Long viewerId);
}
