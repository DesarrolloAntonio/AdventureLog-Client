import SwiftUI
import UIKit
import ImageIO
import ComposeApp

/// A server photo, loaded through the app's authenticated image client (`IosImages`), cached in
/// memory, and drawn to fill its frame. While loading, or if it never loads, [placeholder] shows.
struct RemoteImage<Placeholder: View>: View {
    let url: String?
    /// When set, the photo is decoded as a thumbnail this many points across (at the screen's
    /// scale) and kept in a cache of its own: a map's pins or a list's rows draw many small photos,
    /// and decoding each at full size ran out the cache and the main thread.
    var thumbnail: CGFloat? = nil
    @ViewBuilder var placeholder: Placeholder
    @State private var image: UIImage?
    @Environment(\.displayScale) private var displayScale

    private var cache: NSCache<NSString, UIImage> { thumbnail == nil ? ImageCache.shared : ImageCache.thumbnails }
    private var key: String? { url.map { url in thumbnail.map { "\(url)#\(Int($0 * displayScale))" } ?? url } }

    var body: some View {
        // The size comes from the frame the caller gives (Color.clear takes any), never from the
        // photo: a filled image in a ZStack reports its own overflowing width and widened Home.
        Color.clear
            .overlay { placeholder }
            .overlay {
                if let image {
                    Image(uiImage: image).resizable().scaledToFill()
                }
            }
            .clipped()
            .task(id: url) {
                guard let url, !url.isEmpty, let key else { image = nil; return }
                if let cached = cache.object(forKey: key as NSString) { image = cached; return }
                guard let data = try? await IosImages.shared.data(url: url) else { return }
                let pixels = thumbnail.map { Int($0 * displayScale) }
                let loaded = await Task.detached(priority: .userInitiated) {
                    pixels.map { downsample(data, pixels: $0) } ?? UIImage(data: data)
                }.value
                if let loaded {
                    cache.setObject(loaded, forKey: key as NSString)
                    image = loaded
                }
            }
    }
}

private enum ImageCache {
    static let shared: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.countLimit = 200
        return cache
    }()

    /// Small photos only: a couple of thousand pins' worth is a few tens of megabytes.
    static let thumbnails: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.countLimit = 3000
        return cache
    }()
}

/// A photo decoded straight to a small, already drawn bitmap whose shorter side is [pixels] (so it
/// still fills a square of that size), so the main thread neither holds nor decodes the full photo.
private func downsample(_ data: Data, pixels: Int) -> UIImage? {
    guard let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary) else { return nil }
    var maxPixels = pixels
    if let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
       let w = props[kCGImagePropertyPixelWidth] as? Int, let h = props[kCGImagePropertyPixelHeight] as? Int, min(w, h) > 0 {
        maxPixels = min(pixels * max(w, h) / min(w, h), pixels * 4)
    }
    let options = [
        kCGImageSourceCreateThumbnailFromImageAlways: true,
        kCGImageSourceCreateThumbnailWithTransform: true,
        kCGImageSourceShouldCacheImmediately: true,
        kCGImageSourceThumbnailMaxPixelSize: maxPixels,
    ] as CFDictionary
    return CGImageSourceCreateThumbnailAtIndex(source, 0, options).map { UIImage(cgImage: $0) }
}
