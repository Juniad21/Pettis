package com.pettis;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.PostRateLimiter;
import com.pettis.petid.model.Pet;
import com.pettis.posts.dto.PetPostDtos;
import com.pettis.posts.dto.PetPostDtos.*;
import com.pettis.posts.exception.PostFieldException;
import com.pettis.posts.model.PostMediaType;
import com.pettis.posts.model.PostReportReason;
import com.pettis.posts.service.InteractionService;
import com.pettis.posts.service.PostMediaService;
import com.pettis.posts.service.PostService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.io.ByteArrayInputStream;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

/** Pet Posts and Interactions (Module 2, Pronoy) - plain JUnit with PostFakes, no Spring, no database, no network. */
class PostUnitTests {

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P'};
    private static final byte[] MP4 = {0, 0, 0, 0x20, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
    private static final byte[] WEBM = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0, 0};

    @TempDir
    Path uploads;

    // ---------- validation: DTOs, caption and media ----------

    @Test
    void dtoValidationLimits() {
        assertFalse(VALIDATOR.validate(create("   ", List.of())).isEmpty(), "blank caption");
        assertFalse(VALIDATOR.validate(create("c".repeat(2001), List.of())).isEmpty(), "caption over 2000");
        assertTrue(VALIDATOR.validate(create("c".repeat(2000), List.of())).isEmpty());
        List<MediaInput> seven = Collections.nCopies(7, image(PostFakes.localImage()));
        assertFalse(VALIDATOR.validate(create("Seven photos here", seven)).isEmpty(), "more than 6 media");
        assertFalse(VALIDATOR.validate(new CreatePostRequest("Caption ok", null, null, null,
                List.of("a", "b", "c", "d", "e", "f"), null)).isEmpty(), "more than 5 tags");
        assertFalse(VALIDATOR.validate(new CreatePostRequest("Caption ok", null, "n".repeat(61), null, null, null))
                .isEmpty(), "pet name over 60");
        assertFalse(VALIDATOR.validate(create("Caption ok", List.of(new MediaInput(null, null, "u", null))))
                .isEmpty(), "media without type");
        assertFalse(VALIDATOR.validate(new CommentRequest("x".repeat(501))).isEmpty(), "comment over 500");
        assertFalse(VALIDATOR.validate(new CommentRequest("  ")).isEmpty(), "blank comment");
        assertTrue(VALIDATOR.validate(new CommentRequest("x".repeat(500))).isEmpty());
        assertFalse(VALIDATOR.validate(new ReportRequest(null, null)).isEmpty(), "reason required");
        assertFalse(VALIDATOR.validate(new ReportRequest(PostReportReason.SPAM, "n".repeat(301))).isEmpty());
        assertTrue(VALIDATOR.validate(new ReportRequest(PostReportReason.OTHER, "n".repeat(300))).isEmpty());
    }

    @Test
    void postWithoutMediaNeedsTenCharacterCaption() {
        PostFakes f = new PostFakes(uploads);
        PostFieldException e = assertThrows(PostFieldException.class,
                () -> f.postService.create(f.alice, create("Too short", List.of())));
        assertEquals(PostService.CAPTION_TOO_SHORT, e.getFieldErrors().get("caption"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());

        PostView ok = f.postService.create(f.alice, create("  Ten chars!  ", List.of()));
        assertEquals("Ten chars!", ok.caption());
        PostView shortWithPhoto = f.postService.create(f.alice, create("Hi", List.of(image(PostFakes.localImage()))));
        assertEquals(1, shortWithPhoto.media().size());
    }

    @Test
    void mediaCountVideoLimitAndOrigin() {
        PostFakes f = new PostFakes(uploads);
        List<MediaInput> seven = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            seven.add(image(PostFakes.localImage()));
        }
        assertEquals(PostService.TOO_MANY_MEDIA, fieldError(() -> f.postService.create(f.alice,
                create("Lots of photos", seven)), "media"));

        List<MediaInput> twoVideos = List.of(video(PostFakes.localVideo()), video(PostFakes.localVideo()));
        assertEquals(PostService.TOO_MANY_VIDEOS, fieldError(() -> f.postService.create(f.alice,
                create("Two videos", twoVideos)), "media"));

        // Not stored by this server, wrong extension for the type, or a publicId on a local file
        for (MediaInput bad : List.of(image("https://evil.example.com/cat.jpg"),
                image(PostFakes.BACKEND + "/uploads/../../secret.jpg"),
                new MediaInput(null, PostMediaType.IMAGE, PostFakes.localVideo(), null),
                new MediaInput(null, PostMediaType.VIDEO, PostFakes.localImage(), null),
                new MediaInput(null, PostMediaType.IMAGE, PostFakes.localImage(), "pettis/x"),
                new MediaInput(null, PostMediaType.IMAGE,
                        "https://res.cloudinary.com/" + PostFakes.CLOUD + "/video/upload/v1/a.jpg", null),
                new MediaInput(null, PostMediaType.IMAGE,
                        "https://res.cloudinary.com/other-cloud/image/upload/v1/a.jpg", null))) {
            assertEquals(PostMediaService.UNKNOWN_URL,
                    fieldError(() -> f.postService.create(f.alice, create("Caption ok", List.of(bad))), "media"),
                    bad.url());
        }

        List<MediaInput> six = new ArrayList<>();
        six.add(video(PostFakes.localVideo()));
        for (int i = 0; i < 4; i++) {
            six.add(image(PostFakes.localImage()));
        }
        six.add(new MediaInput(null, PostMediaType.IMAGE, "https://res.cloudinary.com/" + PostFakes.CLOUD
                + "/image/upload/c_limit,w_1600/v1/pettis/pets/posts/abc.jpg", "pettis/pets/posts/abc"));
        PostView v = f.postService.create(f.alice, create("Six is fine", six));
        assertEquals(6, v.media().size());
        assertEquals(PostMediaType.VIDEO, v.media().get(0).type());
        assertEquals(List.of(0, 1, 2, 3, 4, 5), v.media().stream().map(MediaView::position).toList());
    }

    @Test
    void uploadChecksTypeSizeAndContent() throws Exception {
        PostFakes f = new PostFakes(uploads);
        PostMediaService m = f.mediaService;

        assertEquals("image/jpeg", PostMediaService.normaliseType("IMAGE/JPG; charset=binary"));
        assertEquals("video/webm", PostMediaService.normaliseType("video/webm;codecs=vp9"));
        assertEquals(PostMediaType.IMAGE, PostMediaService.typeOf("image/webp"));
        assertEquals(PostMediaType.VIDEO, PostMediaService.typeOf("video/mp4"));

        for (String type : Arrays.asList("image/gif", "image/svg+xml", "text/html", "video/quicktime", null)) {
            PostFieldException e = assertThrows(PostFieldException.class,
                    () -> m.upload(f.alice.getId(), type, "x", 10, new ByteArrayInputStream(JPEG)), String.valueOf(type));
            assertEquals(PostMediaService.WRONG_TYPE, e.getFieldErrors().get("file"));
        }

        // Size: declared (Content-Length) and real
        PostFieldException bigVideo = assertThrows(PostFieldException.class, () -> m.upload(f.alice.getId(),
                "video/mp4", "v.mp4", PostMediaService.MAX_VIDEO_BYTES + 1, new ByteArrayInputStream(MP4)));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, bigVideo.getStatus());
        assertEquals(PostMediaService.TOO_LARGE_VIDEO, bigVideo.getFieldErrors().get("file"));
        byte[] big = Arrays.copyOf(JPEG, (int) PostMediaService.MAX_IMAGE_BYTES + 1);
        PostFieldException bigImage = assertThrows(PostFieldException.class,
                () -> m.upload(f.alice.getId(), "image/jpeg", "a.jpg", -1, new ByteArrayInputStream(big)));
        assertEquals(PostMediaService.TOO_LARGE_IMAGE, bigImage.getFieldErrors().get("file"));
        assertDoesNotThrow(() -> PostMediaService.checkSize(PostMediaType.VIDEO, PostMediaService.MAX_IMAGE_BYTES * 3));
        assertDoesNotThrow(() -> PostMediaService.checkSize(PostMediaType.IMAGE, PostMediaService.MAX_IMAGE_BYTES));

        // Content must match the type; empty files are refused
        assertEquals(PostMediaService.NOT_MATCHING, assertThrows(PostFieldException.class, () -> m.upload(
                f.alice.getId(), "image/png", "a.png", 10, new ByteArrayInputStream("<html>".getBytes())))
                .getFieldErrors().get("file"));
        assertEquals(PostMediaService.EMPTY, assertThrows(PostFieldException.class, () -> m.upload(
                f.alice.getId(), "image/png", "a.png", -1, new ByteArrayInputStream(new byte[0])))
                .getFieldErrors().get("file"));
        assertTrue(PostMediaService.matchesSignature("image/png", PNG));
        assertTrue(PostMediaService.matchesSignature("image/webp", WEBP));
        assertTrue(PostMediaService.matchesSignature("video/webm", WEBM));
        assertFalse(PostMediaService.matchesSignature("video/mp4", WEBM));

        // Without Cloudinary keys the file goes to the local uploads folder, and the URL is accepted for a post
        UploadedMedia photo = m.upload(f.alice.getId(), "image/jpeg", "luna.jpg", JPEG.length,
                new ByteArrayInputStream(JPEG));
        assertEquals(PostMediaType.IMAGE, photo.type());
        assertNull(photo.publicId());
        assertTrue(photo.url().startsWith(PostFakes.BACKEND + "/uploads/") && photo.url().endsWith(".jpg"));
        String name = photo.url().substring(photo.url().lastIndexOf('/') + 1);
        assertTrue(Files.exists(uploads.resolve(name)));
        UploadedMedia clip = m.upload(f.alice.getId(), "video/mp4", "walk.mp4", MP4.length, new ByteArrayInputStream(MP4));
        assertEquals(PostMediaType.VIDEO, clip.type());
        assertTrue(clip.url().endsWith(".mp4"));

        PostView post = f.postService.create(f.alice, create("Walk time", List.of(
                new MediaInput(null, photo.type(), photo.url(), photo.publicId()),
                new MediaInput(null, clip.type(), clip.url(), clip.publicId()))));
        assertEquals(2, post.media().size());
    }

    // ---------- pets, tags, ownership ----------

    @Test
    void petMustBelongToTheAuthorAndIsCopied() {
        PostFakes f = new PostFakes(uploads);
        Pet luna = f.pet(f.alice, "Luna", "Cat");
        Pet rex = f.pet(f.bob, "Rex", "Dog");

        assertEquals(PostService.NOT_YOUR_PET, fieldError(() -> f.postService.create(f.alice,
                new CreatePostRequest("Look at my dog today", rex.getId(), null, null, null, null)), "petId"));
        assertEquals(0, f.posts.size());

        PostView v = f.postService.create(f.alice,
                new CreatePostRequest("Luna in the sun today", luna.getId(), "Ignored", "Fish", null, null));
        assertEquals(luna.getId(), v.petId());
        assertEquals("Luna", v.petName());
        assertEquals("Cat", v.species());

        PostView free = f.postService.create(f.bob,
                new CreatePostRequest("A friend's parrot visiting", null, "  Kiwi ", "Bird", null, null));
        assertNull(free.petId());
        assertEquals("Kiwi", free.petName());
        assertEquals("Bird", free.species());
    }

    @Test
    void tagsAreNormalisedAndFiltersWork() {
        PostFakes f = new PostFakes(uploads);
        PostView v = f.postService.create(f.alice, new CreatePostRequest("Morning walk in the park", null, "Luna",
                "Dog", List.of("#Walk", "walk", " Park-Life ", ""), null));
        assertEquals(List.of("walk", "park-life"), v.tags());
        f.postService.create(f.bob, new CreatePostRequest("Cat nap all afternoon", null, "Milo", "Cat",
                List.of("nap"), null));

        assertEquals(PostService.BAD_TAG, fieldError(() -> f.postService.create(f.alice,
                new CreatePostRequest("Bad tag caption", null, null, null, List.of("two words"), null)), "tags"));
        assertEquals(PostService.TOO_MANY_TAGS, fieldError(() -> f.postService.create(f.alice,
                new CreatePostRequest("Many tags caption", null, null, null,
                        List.of("a", "b", "c", "d", "e", "f"), null)), "tags"));

        assertEquals(List.of("Luna"), petNames(f.postService.feed(f.carol, "dog", null, null, false, false, null, null)));
        assertEquals(List.of("Luna"), petNames(f.postService.feed(f.carol, null, "#WALK", null, false, false, null, null)));
        assertEquals(List.of(), petNames(f.postService.feed(f.carol, null, "wal", null, false, false, null, null)));
        assertEquals(List.of("Milo"), petNames(f.postService.feed(f.carol, null, null, "NAP", false, false, null, null)));
        assertEquals(List.of("Milo"), petNames(f.postService.feed(f.carol, null, null, "milo", false, false, null, null)));
        assertEquals(List.of("Milo", "Luna"), petNames(f.postService.feed(f.carol, null, null, null, false, false, 0, 10)));
        assertEquals(List.of("Luna"), petNames(f.postService.mine(f.alice, null, null)));
        assertEquals(1, f.postService.feed(f.carol, null, null, null, false, false, 1, 1).items().size());

        PostFieldException bad = assertThrows(PostFieldException.class,
                () -> f.postService.feed(f.carol, null, "bad tag", "q".repeat(101), false, false, -1, 0));
        assertTrue(bad.getFieldErrors().keySet().containsAll(List.of("tag", "q", "page", "size")));
    }

    @Test
    void onlyTheAuthorEditsOrDeletesAndDeleteIsSoft() {
        PostFakes f = new PostFakes(uploads);
        PostView v = f.postService.create(f.alice, create("Original caption", List.of(image(PostFakes.localImage()))));
        assertTrue(v.canEdit());
        assertFalse(f.postService.get(f.bob, v.id()).canEdit());

        UpdatePostRequest edit = new UpdatePostRequest("Edited caption", List.of("cute"), null);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.postService.update(f.bob, v.id(), edit)).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.postService.delete(f.bob, v.id())).getStatus());

        PostView edited = f.postService.update(f.alice, v.id(), edit);
        assertEquals("Edited caption", edited.caption());
        assertEquals(List.of("cute"), edited.tags());
        assertEquals(1, edited.media().size(), "media unchanged when not sent");
        assertTrue(edited.updatedAt() != null);

        f.postService.delete(f.alice, v.id());
        assertTrue(f.posts.get(0).isDeleted(), "soft delete keeps the row");
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.postService.get(f.alice, v.id())).getStatus());
        assertEquals(0, f.postService.feed(f.alice, null, null, null, false, false, null, null).totalElements());
    }

    @Test
    void updateReplacesMediaWhenSent() {
        PostFakes f = new PostFakes(uploads);
        PostView v = f.postService.create(f.alice, create("Two photos", List.of(
                image(PostFakes.localImage()), image(PostFakes.localImage()))));
        MediaView first = v.media().get(0);
        MediaView second = v.media().get(1);
        String added = PostFakes.localVideo();

        PostView edited = f.postService.update(f.alice, v.id(), new UpdatePostRequest("Two photos", null, List.of(
                new MediaInput(null, PostMediaType.VIDEO, added, null),
                new MediaInput(second.id(), PostMediaType.IMAGE, second.url(), null))));
        assertEquals(List.of(added, second.url()), edited.media().stream().map(MediaView::url).toList());
        assertTrue(f.media.stream().noneMatch(m -> m.getId().equals(first.id())), "removed media row is gone");

        assertEquals(PostService.CAPTION_TOO_SHORT, fieldError(() -> f.postService.update(f.alice, v.id(),
                new UpdatePostRequest("Short", null, List.of())), "caption"));
        PostView other = f.postService.create(f.bob, create("Bob's own post here", List.of(image(PostFakes.localImage()))));
        Long foreign = other.media().get(0).id();
        assertTrue(fieldError(() -> f.postService.update(f.alice, v.id(), new UpdatePostRequest("Two photos", null,
                List.of(new MediaInput(foreign, PostMediaType.IMAGE, other.media().get(0).url(), null)))), "media")
                .contains("does not belong"));
    }

    // ---------- likes and saves ----------

    @Test
    void likeAndSaveTogglesAndCounts() {
        PostFakes f = new PostFakes(uploads);
        Long id = f.postService.create(f.alice, create("Luna's birthday party", List.of())).id();

        LikeResult bobLikes = f.interactions.toggleLike(f.bob, id);
        assertTrue(bobLikes.liked());
        assertEquals(1, bobLikes.likeCount());
        assertEquals(2, f.interactions.toggleLike(f.carol, id).likeCount());
        PostView forBob = f.postService.get(f.bob, id);
        assertEquals(2, forBob.likeCount());
        assertTrue(forBob.likedByMe());
        assertFalse(f.postService.get(f.dave, id).likedByMe());

        LikeResult unlike = f.interactions.toggleLike(f.bob, id);
        assertFalse(unlike.liked());
        assertEquals(1, unlike.likeCount());
        assertFalse(f.postService.get(f.bob, id).likedByMe());
        assertEquals(2, f.likes.size(), "unlike keeps the row (inactive), so the count comes from active rows");
        assertTrue(f.interactions.toggleLike(f.bob, id).liked());
        assertEquals(2, f.postService.get(f.alice, id).likeCount());

        assertTrue(f.interactions.toggleSave(f.bob, id).saved());
        assertTrue(f.postService.get(f.bob, id).savedByMe());
        assertFalse(f.postService.get(f.carol, id).savedByMe());
        assertEquals(List.of(id), ids(f.postService.saved(f.bob, null, null)));
        assertEquals(List.of(), ids(f.postService.saved(f.carol, null, null)));
        assertFalse(f.interactions.toggleSave(f.bob, id).saved());
        assertEquals(List.of(), ids(f.postService.saved(f.bob, null, null)));
    }

    @Test
    void authorIsNotifiedOnceForLikesAndForEachComment() {
        PostFakes f = new PostFakes(uploads);
        Long id = f.postService.create(f.alice,
                new CreatePostRequest("Luna learned a new trick", null, "Luna", "Dog", null, null)).id();

        f.interactions.toggleLike(f.alice, id);
        f.interactions.addComment(f.alice, id, new CommentRequest("Thanks everyone!"));
        assertEquals(0, f.notifications.size(), "never for the author's own actions");

        f.interactions.toggleLike(f.bob, id);
        f.interactions.toggleLike(f.bob, id);
        f.interactions.toggleLike(f.bob, id);
        assertEquals(1, f.notifications.size(), "only the first like by a user");
        String[] like = f.notifications.get(0);
        assertEquals("topic-1", like[0]);
        assertEquals("Bob liked your post about Luna.", like[2]);
        assertEquals("http://localhost:3000/posts/" + id, like[3]);

        f.interactions.addComment(f.bob, id, new CommentRequest("So clever!"));
        assertEquals(2, f.notifications.size());
        assertTrue(f.notifications.get(1)[2].endsWith(": So clever!"));
        for (String[] n : f.notifications) {
            for (User u : f.users) {
                assertFalse(String.join(" ", n).contains(u.getEmail()));
                assertFalse(String.join(" ", n).contains(u.getPhone()));
            }
        }

        f.notificationsFail = true;
        CommentView still = f.interactions.addComment(f.carol, id, new CommentRequest("Works even if ntfy is down"));
        assertEquals("Works even if ntfy is down", still.body());
        assertTrue(f.interactions.toggleLike(f.carol, id).liked());
    }

    // ---------- comments ----------

    @Test
    void commentEditAndDeletePermissions() {
        PostFakes f = new PostFakes(uploads);
        Long postId = f.postService.create(f.alice, create("Who wants a walk?", List.of())).id();
        CommentView bobs = f.interactions.addComment(f.bob, postId, new CommentRequest("  Me!  "));
        assertEquals("Me!", bobs.body());
        assertTrue(bobs.mine() && bobs.canEdit() && bobs.canDelete());
        assertEquals("Bob Karim", bobs.author().displayName());

        CommentView forAlice = f.interactions.listComments(f.alice, postId, null, null).items().get(0);
        assertFalse(forAlice.canEdit(), "the post author cannot edit others' comments");
        assertTrue(forAlice.canDelete(), "but can delete them");
        CommentView forCarol = f.interactions.listComments(f.carol, postId, null, null).items().get(0);
        assertFalse(forCarol.canEdit() || forCarol.canDelete());

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> f.interactions.editComment(
                f.carol, bobs.id(), new CommentRequest("hacked"))).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> f.interactions.editComment(
                f.alice, bobs.id(), new CommentRequest("hacked"))).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.interactions.deleteComment(f.carol, bobs.id())).getStatus());

        CommentView edited = f.interactions.editComment(f.bob, bobs.id(), new CommentRequest("Me please!"));
        assertEquals("Me please!", edited.body());
        assertTrue(edited.editedAt() != null);

        CommentView carols = f.interactions.addComment(f.carol, postId, new CommentRequest("Me too"));
        f.interactions.deleteComment(f.carol, carols.id()); // own comment
        assertEquals(1, f.postService.get(f.alice, postId).commentCount(), "removed comments are not counted");

        CommentView removed = f.interactions.deleteComment(f.alice, bobs.id()); // post author removes any comment
        assertTrue(removed.deleted());
        assertEquals(InteractionService.REMOVED, removed.body());
        assertNull(removed.author());
        assertTrue(f.comments.get(0).isDeleted() && "Me please!".equals(f.comments.get(0).getBody()),
                "soft delete keeps the row");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> f.interactions.editComment(
                f.bob, bobs.id(), new CommentRequest("back"))).getStatus());
        assertDoesNotThrow(() -> f.interactions.deleteComment(f.bob, bobs.id()), "deleting twice is harmless");

        CommentPage page = f.interactions.listComments(f.dave, postId, null, null);
        assertEquals(2, page.totalElements());
        assertTrue(page.items().stream().allMatch(c -> c.deleted() && c.author() == null
                && InteractionService.REMOVED.equals(c.body())));
        assertEquals(0, f.postService.get(f.alice, postId).commentCount());

        assertEquals("Write a comment first", fieldError(() -> f.interactions.addComment(f.bob, postId,
                new CommentRequest("   ")), "body"));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> f.interactions.editComment(
                f.bob, 99999L, new CommentRequest("x"))).getStatus());
    }

    // ---------- reports ----------

    @Test
    void threeReportsHideThePostFromEveryoneButTheAuthor() {
        PostFakes f = new PostFakes(uploads);
        Long id = f.postService.create(f.alice, create("Totally normal post", List.of())).id();
        User erin = PostFakes.user(5L, "Erin Shah");

        report(f, f.bob, id);
        report(f, f.carol, id);
        assertTrue(f.postService.get(f.dave, id) != null, "two reports: still visible");
        assertFalse(f.postService.get(f.alice, id).hiddenUnderReview());
        assertTrue(f.postService.get(f.bob, id).reportedByMe());
        report(f, f.dave, id);

        for (User other : List.of(f.bob, f.carol, f.dave, erin)) {
            assertEquals(0, f.postService.feed(other, null, null, null, false, false, null, null).totalElements());
            assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                    () -> f.postService.get(other, id)).getStatus());
            assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                    () -> f.interactions.toggleLike(other, id)).getStatus());
            assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                    () -> f.interactions.addComment(other, id, new CommentRequest("hi"))).getStatus());
            assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                    () -> f.interactions.listComments(other, id, null, null)).getStatus());
        }
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> report(f, erin, id)).getStatus(), "a hidden post cannot be reported again");

        PostView own = f.postService.get(f.alice, id);
        assertTrue(own.hiddenUnderReview());
        assertEquals(List.of(id), ids(f.postService.feed(f.alice, null, null, null, false, false, null, null)));
        assertTrue(f.postService.mine(f.alice, null, null).items().get(0).hiddenUnderReview());
        assertEquals(3, f.reports.size(), "reports are kept");
        assertFalse(f.posts.get(0).isDeleted(), "the post is hidden, not deleted");
    }

    @Test
    void cannotReportOwnPostAndOnlyOncePerUser() {
        PostFakes f = new PostFakes(uploads);
        Long id = f.postService.create(f.alice, create("Report rules check", List.of())).id();

        ApiException own = assertThrows(ApiException.class, () -> report(f, f.alice, id));
        assertEquals(HttpStatus.BAD_REQUEST, own.getStatus());
        assertEquals(InteractionService.OWN_POST, own.getMessage());

        ReportResult r = f.interactions.report(f.bob, id, new ReportRequest(PostReportReason.MISLEADING, "  odd  "));
        assertTrue(r.reported());
        assertEquals("odd", f.reports.get(0).getNote());
        ApiException twice = assertThrows(ApiException.class, () -> report(f, f.bob, id));
        assertEquals(HttpStatus.CONFLICT, twice.getStatus());
        assertEquals(InteractionService.ALREADY_REPORTED, twice.getMessage());
        assertEquals(1, f.reports.size());
    }

    // ---------- rate limits ----------

    @Test
    void hourlyLimitsForPostsAndComments() {
        PostFakes f = new PostFakes(uploads);
        Long first = null;
        for (int i = 0; i < PostRateLimiter.POSTS_PER_HOUR; i++) {
            Long id = f.postService.create(f.alice, create("Post number " + i, List.of())).id();
            first = first == null ? id : first;
        }
        ApiException tooMany = assertThrows(ApiException.class,
                () -> f.postService.create(f.alice, create("One too many", List.of())));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, tooMany.getStatus());
        assertEquals(PostRateLimiter.TOO_MANY_POSTS, tooMany.getMessage());
        assertDoesNotThrow(() -> f.postService.create(f.bob, create("Bob is not limited", List.of())));
        // A refused invalid post does not use up the quota
        PostFakes g = new PostFakes(uploads);
        for (int i = 0; i < 20; i++) {
            assertThrows(PostFieldException.class, () -> g.postService.create(g.alice, create("short", List.of())));
        }
        assertDoesNotThrow(() -> g.postService.create(g.alice, create("Valid after refusals", List.of())));

        Long postId = first;
        for (int i = 0; i < PostRateLimiter.COMMENTS_PER_HOUR; i++) {
            f.interactions.addComment(f.bob, postId, new CommentRequest("Comment " + i));
        }
        ApiException tooManyComments = assertThrows(ApiException.class,
                () -> f.interactions.addComment(f.bob, postId, new CommentRequest("one more")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, tooManyComments.getStatus());
        assertEquals(PostRateLimiter.TOO_MANY_COMMENTS, tooManyComments.getMessage());

        f.advance(Duration.ofHours(1));
        assertDoesNotThrow(() -> f.postService.create(f.alice, create("A new hour", List.of())));
        assertDoesNotThrow(() -> f.interactions.addComment(f.bob, postId, new CommentRequest("again")));
    }

    // ---------- privacy ----------

    @Test
    void noResponseDtoHasEmailPhoneOrPasswordFields() {
        List<String> offending = new ArrayList<>();
        Set<Class<?>> seen = new HashSet<>();
        for (Class<?> c : PetPostDtos.class.getDeclaredClasses()) {
            collectSensitive(c, seen, offending);
        }
        assertTrue(offending.isEmpty(), "sensitive fields: " + offending);
    }

    @Test
    void responsesNeverContainSecrets() throws Exception {
        PostFakes f = new PostFakes(uploads);
        Pet luna = f.pet(f.alice, "Luna", "Cat");
        Long id = f.postService.create(f.alice, new CreatePostRequest("Luna says hello to all", luna.getId(), null,
                null, List.of("hello"), List.of(image(PostFakes.localImage())))).id();
        f.interactions.toggleLike(f.bob, id);
        f.interactions.toggleSave(f.bob, id);
        f.interactions.addComment(f.bob, id, new CommentRequest("Hi Luna"));

        List<Object> responses = List.of(
                f.postService.get(f.bob, id),
                f.postService.feed(f.bob, null, null, null, false, false, null, null),
                f.postService.saved(f.bob, null, null),
                f.interactions.listComments(f.carol, id, null, null),
                f.interactions.toggleLike(f.carol, id),
                f.interactions.report(f.carol, id, new ReportRequest(PostReportReason.OTHER, null)));
        for (Object r : responses) {
            String json = JSON.writeValueAsString(r);
            for (User u : f.users) {
                for (String secret : List.of(u.getEmail(), u.getPhone(), u.getPasswordHash(), u.getNtfyTopic())) {
                    assertFalse(json.contains(secret), "response leaks " + secret + ": " + json);
                }
            }
            String lower = json.toLowerCase(Locale.ROOT);
            for (String key : List.of("\"email\"", "\"phone\"", "password", "ntfy", "ownerphone")) {
                assertFalse(lower.contains(key), "response has a " + key + " field: " + json);
            }
        }
    }

    // ---------- helpers ----------

    private static CreatePostRequest create(String caption, List<MediaInput> media) {
        return new CreatePostRequest(caption, null, null, null, null, media);
    }

    private static MediaInput image(String url) {
        return new MediaInput(null, PostMediaType.IMAGE, url, null);
    }

    private static MediaInput video(String url) {
        return new MediaInput(null, PostMediaType.VIDEO, url, null);
    }

    private static void report(PostFakes f, User u, Long id) {
        f.interactions.report(u, id, new ReportRequest(PostReportReason.SPAM, null));
    }

    private static String fieldError(org.junit.jupiter.api.function.Executable call, String field) {
        PostFieldException e = assertThrows(PostFieldException.class, call);
        assertTrue(e.getFieldErrors().containsKey(field), "expected an error on " + field + ": " + e.getFieldErrors());
        return e.getFieldErrors().get(field);
    }

    private static List<Long> ids(PostPage page) {
        return page.items().stream().map(PostView::id).toList();
    }

    private static List<String> petNames(PostPage page) {
        return page.items().stream().map(PostView::petName).toList();
    }

    private static void collectSensitive(Class<?> c, Set<Class<?>> seen, List<String> offending) {
        if (!c.isRecord() || !seen.add(c)) {
            return;
        }
        for (RecordComponent rc : c.getRecordComponents()) {
            String n = rc.getName().toLowerCase(Locale.ROOT);
            if (n.contains("email") || n.contains("phone") || n.contains("password") || n.contains("hash")
                    || n.contains("ntfy")) {
                offending.add(c.getSimpleName() + "." + rc.getName());
            }
            if (rc.getType() == User.class || rc.getType() == Pet.class) {
                offending.add(c.getSimpleName() + "." + rc.getName() + " is an entity");
            }
            collectSensitive(rc.getType(), seen, offending);
            Type g = rc.getGenericType();
            if (g instanceof ParameterizedType pt) {
                for (Type arg : pt.getActualTypeArguments()) {
                    if (arg instanceof Class<?> argClass) {
                        collectSensitive(argClass, seen, offending);
                    }
                }
            }
        }
    }
}
