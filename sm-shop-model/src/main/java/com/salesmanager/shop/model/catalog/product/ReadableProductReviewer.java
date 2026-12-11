package com.salesmanager.shop.model.catalog.product;

import java.io.Serializable;

/**
 * Public view of the author of a product review: no contact or address data.
 */
public class ReadableProductReviewer implements Serializable {

	private static final long serialVersionUID = 1L;
	private Long id;
	private String displayName;

	public Long getId() {
		return id;
	}
	public void setId(Long id) {
		this.id = id;
	}
	public String getDisplayName() {
		return displayName;
	}
	public void setDisplayName(String displayName) {
		this.displayName = displayName;
	}

}
