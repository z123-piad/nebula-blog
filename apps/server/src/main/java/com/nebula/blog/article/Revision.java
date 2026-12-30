package com.nebula.blog.article;

import jakarta.persistence.*;
import java.time.Instant;

/** Immutable snapshot taken before each author edit. */
@Entity
@Table(name="article_revisions", indexes=@Index(name="revision_lookup",columnList="article_id,id"))
public class Revision {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @Column(name="article_id",nullable=false) public Long articleId;
    public Instant savedAt;
    public String title;
    @Column(length=500) public String summary;
    @Column(columnDefinition="text") public String content;
    @Column(length=300) public String tags;
    public Long categoryId;
    public boolean pinned;
    public String cover;
    protected Revision() {}
    Revision(Article a) {
        articleId=a.getId(); savedAt=Instant.now(); title=a.getTitle(); summary=a.getSummary();
        content=a.getContent(); tags=a.getTags(); categoryId=a.getCategoryId();
        pinned=a.isPinned(); cover=a.getCover();
    }
}
