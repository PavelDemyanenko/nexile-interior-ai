package com.designgen.application.ai;

/** What a product does in one generation: how the image model is told to use its photo (or not to see it at all). */
public enum RefRole {
    /** restyle the room's existing big piece (e.g. the sofa) to look like this product, in place */
    REPLACE,
    /** add this product in a free floor zone without moving anything */
    ADD,
    /** small decor/lighting/art/textile item to include */
    DECOR,
    /** shown to the user as a suggestion only; the photo is not sent to the image model */
    RECOMMEND
}
