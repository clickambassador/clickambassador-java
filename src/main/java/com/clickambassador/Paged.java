package com.clickambassador;

import java.util.List;

/** One page of a list: the items and where the page sits in the whole list. */
public interface Paged<T> {
  List<T> data();

  PageInfo pagination();
}
