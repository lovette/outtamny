package io.github.lovette.outtamny.mnyobject;

import java.util.Collection;

/**
 * Interface providing methods to retrieve and create MnyObjects from MnyFile.
 */
public interface IMnyFile {
    /**
     * Arguments for creating an object with createObject().
     *
     * @param <T> The type of object to create.
     */
    interface CreateObjectArgs<T extends MnyObject> {
        Class<T> getTargetType();
    }

    /**
     * Get an object by its type and ID.
     *
     * @param <T> The type of the object to find.
     * @param type The class of the object to find.
     * @param id The ID of the object to find.
     * @return The object of the specified type with the given ID.
     * @throws IllegalStateException if the object with the specified ID does not exist.
     */
    <T> T getObjectById(Class<T> type, int id);

    /**
     * Get all objects of the specified type.
     *
     * @param <T> The type of the objects to find.
     * @param type The class of the objects to find.
     * @return A collection of all objects of the specified type.
     */
    <T extends MnyObject> Collection<T> getAllObjects(Class<T> type);

    /**
     * Creates or finds an object using the arguments for its type.
     *
     * @param <T> The type of object to create.
     * @param args The arguments required for that object type.
     * @return The existing or newly created object.
     * @throws IllegalArgumentException if the type or arguments are unsupported.
     */
    <T extends MnyObject> T createObject(CreateObjectArgs<T> args);

    /**
     * Checks if the given category ID corresponds to an "unassigned" category.
     *
     * @param hcat The ID of the category to check, can be null.
     * @return True if the category is unassigned, false otherwise.
     */
    boolean isAnUnassignedCategory(int hcat);
}
