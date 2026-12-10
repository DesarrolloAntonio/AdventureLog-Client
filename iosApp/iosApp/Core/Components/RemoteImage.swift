import SwiftUI
import UIKit
import ImageIO
import ComposeApp

/// A server photo, loaded through the app's authenticated image client (`IosImages`), cached in
/// memory, and drawn to fill its frame. While loading, or if it never loads, [placeholder] shows.
struct RemoteImage<Placeholder: View>: View {
    let url: String?
    /// When set, the photo is decoded as a square thumbnail this many points across (at the
    /// screen's scale) and kept in a cache of its own: a map draws hundreds of small photos, and
    /// decoding each at full size ran out the cache and the main thread.
    var thumbnail: CGFloat? = nil
    @ViewBuilder var placeholder: Placeholder
    @State private var image: UIImage?
    @Environment(\.displayScale) private var displayScale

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
                guard let url, !url.isEmpty else { image = nil; return }
                let pixels = thumbnail.map { Int($0 * displayScale) }
                if let cached = PhotoLoader.cached(url, pixels: pixels) { image = cached; return }
                if let loaded = await PhotoLoader.load(url, pixels: pixels) { image = loaded }
            }
    }
}

/// Server photos, loaded through the app's authenticated client and cached in memory: full size,
/// or, given [pixels], as a square thumbnail that many pixels across. The download starts on the
/// main actor, as it always has; only the decoding runs off it.
@MainActor
enum PhotoLoader {
    static func cached(_ url: String, pixels: Int?) -> UIImage? {
        cache(pixels).object(forKey: key(url, pixels) as NSString)
    }

    static func load(_ url: String, pixels: Int?) async -> UIImage? {
        if let cached = cached(url, pixels: pixels) { return cached }
        guard let data = try? await IosImages.shared.data(url: url) else { return nil }
        let loaded = await Task.detached(priority: .userInitiated) {
            pixels.map { downsample(data, pixels: $0) } ?? UIImage(data: data)
        }.value
        if let loaded {
            let bytes = loaded.cgImage.map { $0.bytesPerRow * $0.height } ?? 0
            cache(pixels).setObject(loaded, forKey: key(url, pixels) as NSString, cost: bytes)
        }
        return loaded
    }

    private static func cache(_ pixels: Int?) -> NSCache<NSString, UIImage> {
        pixels == nil ? ImageCache.shared : ImageCache.thumbnails
    }

    private static func key(_ url: String, _ pixels: Int?) -> String {
        pixels.map { "\(url)#\($0)" } ?? url
    }
}

private enum ImageCache {
    static let shared: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.countLimit = 200
        return cache
    }()

    /// Small photos only, capped by their decoded size: a 44 pt pin at 3x is about 70 KB, so this
    /// holds the photos of the best part of a thousand pins.
    static let thumbnails: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.totalCostLimit = 64 * 1024 * 1024
        return cache
    }()
}

/// A photo decoded straight to a small, already drawn bitmap, cropped to the [pixels]-wide square
/// in its middle (what a round pin or a square tile shows of it), so the main thread neither holds
/// nor decodes the full photo, and the cache holds no pixels that are never drawn.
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
    guard let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, options) else { return nil }
    let side = min(thumbnail.width, thumbnail.height)
    let square = CGRect(x: (thumbnail.width - side) / 2, y: (thumbnail.height - side) / 2, width: side, height: side)
    // Drawn into a bitmap of its own: a cropped image keeps the whole one it was cut from alive.
    guard side < max(thumbnail.width, thumbnail.height), let cropped = thumbnail.cropping(to: square),
          let srgb = CGColorSpace(name: CGColorSpace.sRGB),
          let context = CGContext(data: nil, width: side, height: side, bitsPerComponent: 8, bytesPerRow: 0, space: srgb,
                                  bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue)
    else { return UIImage(cgImage: thumbnail) }
    context.draw(cropped, in: CGRect(x: 0, y: 0, width: side, height: side))
    return UIImage(cgImage: context.makeImage() ?? thumbnail)
}
