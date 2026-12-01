package com.careerform.notification.dto.response;

import java.util.List;

import com.careerform.notification.domain.JobCategories.Category;

/** 직무 분류 정본의 버전과 대분류·소분류(code, label). */
public record CategoriesResponse(int version, List<Category> categories) { }
