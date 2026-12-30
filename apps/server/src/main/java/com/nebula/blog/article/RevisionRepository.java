package com.nebula.blog.article;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RevisionRepository extends JpaRepository<Revision, Long> {
    List<Revision> findTop30ByArticleIdOrderByIdDesc(Long articleId);
    void deleteByArticleId(Long articleId);
}
