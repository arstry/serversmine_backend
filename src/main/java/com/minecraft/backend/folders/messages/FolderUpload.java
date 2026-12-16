package com.minecraft.backend.folders.messages;

import java.util.List;

/**
 * Files to merge into one folder of the data volume: new ones are created,
 * existing ones replaced, the others left as they are.
 *
 * @param folder the folder they go into, e.g. config
 * @param files  the files, each with its path inside the folder
 */
public record FolderUpload(String folder, List<FolderFile> files) {
}
