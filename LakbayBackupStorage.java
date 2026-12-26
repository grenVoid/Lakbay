
package com.example.lakbay;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.IOException;

public final class LakbayBackupStorage {

    private static final String PREFS_NAME =
            "lakbay_managed_backup";

    private static final String KEY_TREE_URI =
            "managed_backup_tree_uri";

    public static final String FOLDER_NAME =
            ".LakbayRecovery";

    public static final String BACKUP_FILE_NAME =
            "Lakbay_Recovery.lkb";

    private static final String BACKUP_MIME_TYPE =
            "application/octet-stream";

    private LakbayBackupStorage() {
    }

    public static boolean isLocationConfigured(Context context) {

        return getSavedTreeUri(context) != null;
    }

    public static void saveLocation(
            Context context,
            Intent result
    ) throws Exception {

        if (result == null || result.getData() == null) {
            throw new IOException("No backup folder was selected.");
        }

        Uri treeUri = result.getData();

        int grantedFlags = result.getFlags()
                & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

        if ((grantedFlags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0
                || (grantedFlags & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0) {

            throw new IOException(
                    "The selected folder did not grant read and write access."
            );
        }

        context.getContentResolver().takePersistableUriPermission(
                treeUri,
                grantedFlags
        );

        context.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                ).edit()
                .putString(KEY_TREE_URI, treeUri.toString())
                .apply();

        getOrCreateBackupFolder(context);
    }

    public static Uri getExistingBackupUri(Context context)
            throws Exception {

        Uri treeUri = requireTreeUri(context);

        Uri folderUri = findChild(
                context.getContentResolver(),
                treeUri,
                getRootDocumentUri(treeUri),
                FOLDER_NAME,
                Document.MIME_TYPE_DIR
        );

        if (folderUri == null) {
            return null;
        }

        return findChild(
                context.getContentResolver(),
                treeUri,
                folderUri,
                BACKUP_FILE_NAME,
                BACKUP_MIME_TYPE
        );
    }

    public static Uri getOrCreateBackupUri(Context context)
            throws Exception {

        ContentResolver resolver = context.getContentResolver();

        Uri treeUri = requireTreeUri(context);
        Uri folderUri = getOrCreateBackupFolder(context);

        Uri existingFile = findChild(
                resolver,
                treeUri,
                folderUri,
                BACKUP_FILE_NAME,
                BACKUP_MIME_TYPE
        );

        if (existingFile != null) {
            return existingFile;
        }

        Uri createdFile = DocumentsContract.createDocument(
                resolver,
                folderUri,
                BACKUP_MIME_TYPE,
                BACKUP_FILE_NAME
        );

        if (createdFile == null) {
            throw new IOException(
                    "Unable to create the Lakbay recovery file."
            );
        }

        return createdFile;
    }

    public static boolean deleteManagedBackup(Context context)
            throws Exception {

        Uri backupUri = getExistingBackupUri(context);

        if (backupUri == null) {
            return false;
        }

        return DocumentsContract.deleteDocument(
                context.getContentResolver(),
                backupUri
        );
    }

    public static Uri getSavedTreeUri(Context context) {

        String savedUri = context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        ).getString(KEY_TREE_URI, null);

        if (savedUri == null || savedUri.trim().isEmpty()) {
            return null;
        }

        try {
            return Uri.parse(savedUri);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public static void forgetLocation(Context context) {

        Uri treeUri = getSavedTreeUri(context);

        if (treeUri != null) {

            try {
                context.getContentResolver()
                        .releasePersistableUriPermission(
                                treeUri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        );
            } catch (SecurityException ignored) {
            }
        }

        context.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                ).edit()
                .remove(KEY_TREE_URI)
                .apply();
    }

    private static Uri requireTreeUri(Context context)
            throws IOException {

        Uri treeUri = getSavedTreeUri(context);

        if (treeUri == null) {
            throw new IOException(
                    "Choose a backup folder before using managed backup."
            );
        }

        boolean permissionFound = false;

        for (android.content.UriPermission permission :
                context.getContentResolver()
                        .getPersistedUriPermissions()) {

            if (permission.getUri().equals(treeUri)
                    && permission.isReadPermission()
                    && permission.isWritePermission()) {

                permissionFound = true;
                break;
            }
        }

        if (!permissionFound) {
            throw new IOException(
                    "Lakbay no longer has access to the selected backup folder. Select it again."
            );
        }

        return treeUri;
    }

    private static Uri getRootDocumentUri(Uri treeUri) {

        String rootDocumentId =
                DocumentsContract.getTreeDocumentId(treeUri);

        return DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                rootDocumentId
        );
    }

    private static Uri getOrCreateBackupFolder(Context context)
            throws Exception {

        ContentResolver resolver = context.getContentResolver();
        Uri treeUri = requireTreeUri(context);
        Uri rootUri = getRootDocumentUri(treeUri);

        Uri existingFolder = findChild(
                resolver,
                treeUri,
                rootUri,
                FOLDER_NAME,
                Document.MIME_TYPE_DIR
        );

        if (existingFolder != null) {
            return existingFolder;
        }

        Uri createdFolder = DocumentsContract.createDocument(
                resolver,
                rootUri,
                Document.MIME_TYPE_DIR,
                FOLDER_NAME
        );

        if (createdFolder == null) {
            throw new IOException(
                    "Unable to create the Lakbay recovery folder."
            );
        }

        return createdFolder;
    }

    private static Uri findChild(
            ContentResolver resolver,
            Uri treeUri,
            Uri parentUri,
            String expectedName,
            String expectedMimeType
    ) throws IOException {

        String parentDocumentId =
                DocumentsContract.getDocumentId(parentUri);

        Uri childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(
                        treeUri,
                        parentDocumentId
                );

        String[] projection = {
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE
        };

        try (Cursor cursor = resolver.query(
                childrenUri,
                projection,
                null,
                null,
                null
        )) {

            if (cursor == null) {
                throw new IOException(
                        "Unable to read the selected backup folder."
                );
            }

            int idColumn = cursor.getColumnIndex(
                    Document.COLUMN_DOCUMENT_ID
            );

            int nameColumn = cursor.getColumnIndex(
                    Document.COLUMN_DISPLAY_NAME
            );

            int typeColumn = cursor.getColumnIndex(
                    Document.COLUMN_MIME_TYPE
            );

            if (idColumn < 0 || nameColumn < 0 || typeColumn < 0) {
                throw new IOException(
                        "The selected storage provider returned incomplete file information."
                );
            }

            while (cursor.moveToNext()) {

                String name = cursor.getString(nameColumn);
                String mimeType = cursor.getString(typeColumn);

                if (expectedName.equals(name)
                        && expectedMimeType.equals(mimeType)) {

                    String documentId = cursor.getString(idColumn);

                    return DocumentsContract.buildDocumentUriUsingTree(
                            treeUri,
                            documentId
                    );
                }
            }
        }

        return null;
    }
}
