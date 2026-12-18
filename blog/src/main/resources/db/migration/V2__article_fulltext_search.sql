-- V1.5.2 中文全文检索索引
-- 使用 MySQL 内置 ngram 解析器（ngram_token_size 默认 2），比 LIKE '%kw%' 更适合中文分词召回。
-- 注意：搜索语句中的 MATCH 列必须与索引列完全一致（title, content），否则无法命中该索引。
ALTER TABLE `article`
    ADD FULLTEXT INDEX `ft_article_title_content` (`title`, `content`) WITH PARSER ngram;
