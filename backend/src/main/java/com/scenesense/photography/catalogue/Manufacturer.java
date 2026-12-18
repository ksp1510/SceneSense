package com.scenesense.photography.catalogue;

/** The catalogue's manufacturers (PROJECT-INSTRUCTIONS §5). */
public enum Manufacturer {
  CANON("Canon"),
  SONY("Sony"),
  NIKON("Nikon"),
  FUJIFILM("Fujifilm"),
  PANASONIC("Panasonic"),
  OM_SYSTEM("OM System"),
  RICOH("Ricoh");

  private final String displayName;

  Manufacturer(String displayName) {
    this.displayName = displayName;
  }

  public String displayName() {
    return displayName;
  }
}
