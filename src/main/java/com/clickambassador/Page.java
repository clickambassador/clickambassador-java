package com.clickambassador;

import java.util.List;

/**
 * One page of a list.
 *
 * @param data the items of this page
 * @param pagination where this page sits in the whole list
 */
public record Page<T>(List<T> data, PageInfo pagination) implements Paged<T> {}
