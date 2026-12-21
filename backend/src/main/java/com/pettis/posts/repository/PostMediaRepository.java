// Photos and videos of posts.
// Feature: Pet Posts.
package com.pettis.posts.repository;

import com.pettis.posts.model.PostMedia;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Photos and videos of pet posts. */
public interface PostMediaRepository extends JpaRepository<PostMedia, Long> {

    /** The media of a page of posts in one query, in display order. */
    @Query("select m from PostMedia m where m.post.id in :postIds order by m.post.id, m.position, m.id")
    List<PostMedia> findForPosts(@Param("postIds") Collection<Long> postIds);
}
