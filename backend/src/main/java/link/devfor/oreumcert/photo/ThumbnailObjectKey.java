package link.devfor.oreumcert.photo;

public final class ThumbnailObjectKey {
    private ThumbnailObjectKey() {}

    public static String fromPhotoObjectKey(String photoObjectKey) {
        int extension = photoObjectKey.lastIndexOf('.');
        if (extension < 0 || extension < photoObjectKey.lastIndexOf('/')) {
            throw new IllegalArgumentException("유효한 사진 객체 키가 아닙니다.");
        }
        return photoObjectKey.substring(0, extension) + ".thumb.png";
    }
}
