# Generates the Android adaptive-icon layers from the shipped logo.
#
#   powershell -ExecutionPolicy Bypass -File scripts/make-adaptive-icon.ps1
#
# Outputs (relative to android/app/src/main/res):
#   mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_foreground.png
#   mipmap-{...}/ic_launcher_monochrome.png
#   mipmap-{...}/ic_launcher_round.png
#   and re-crops the legacy ic_launcher.png to a rounded plate
#
# Why a script: the adaptive icon needs the brass mark with a transparent
# background, while the master is a JPEG with no alpha. The background is keyed
# by luminance, the colour is unmixed against that background, and the mark is
# cropped to its bounding box so it scales by the visible glyph rather than by
# the master's wide empty margin. Re-run after the logo changes; the background
# colour in ic_launcher_background.xml and the 56% content scale are deliberate
# - see docs/04-ANDROID-SPEC.md.

param(
    [string]$Source = (Join-Path $PSScriptRoot "..\..\web\src\app\icon.png"),
    [string]$ResDir = (Join-Path $PSScriptRoot "..\app\src\main\res"),
    [double]$ContentFraction = 0.56
)

$code = @"
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.IO;

public static class AdaptiveIcon
{
    static double Lum(int r, int g, int b) { return 0.2126 * r + 0.7152 * g + 0.0722 * b; }
    static int Clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    public static void Build(string srcPath, string resDir, double contentFraction)
    {
        using (var src = new Bitmap(srcPath))
        {
            int w = src.Width, h = src.Height;

            // The logo's own backdrop: average a 6px band around the edge.
            double br = 0, bg = 0, bb = 0; int n = 0;
            for (int x = 0; x < w; x++)
            {
                for (int d = 0; d < 6; d++)
                {
                    Color a = src.GetPixel(x, d), b = src.GetPixel(x, h - 1 - d);
                    br += a.R + b.R; bg += a.G + b.G; bb += a.B + b.B; n += 2;
                }
            }
            for (int y = 0; y < h; y++)
            {
                for (int d = 0; d < 6; d++)
                {
                    Color a = src.GetPixel(d, y), b = src.GetPixel(w - 1 - d, y);
                    br += a.R + b.R; bg += a.G + b.G; bb += a.B + b.B; n += 2;
                }
            }
            br /= n; bg /= n; bb /= n;
            double lb = Lum((int)br, (int)bg, (int)bb);

            double lmax = lb + 1;
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                {
                    Color c = src.GetPixel(x, y);
                    double l = Lum(c.R, c.G, c.B);
                    if (l > lmax) lmax = l;
                }

            var colour = new Bitmap(w, h, PixelFormat.Format32bppArgb);
            var mono = new Bitmap(w, h, PixelFormat.Format32bppArgb);

            int minX = w, minY = h, maxX = -1, maxY = -1;

            for (int y = 0; y < h; y++)
            {
                for (int x = 0; x < w; x++)
                {
                    Color c = src.GetPixel(x, y);
                    double l = Lum(c.R, c.G, c.B);
                    double a = (l - lb) / (lmax - lb);
                    if (a < 0.0) a = 0.0; if (a > 1.0) a = 1.0;
                    if (a < 0.08) a = 0.0;

                    int alpha = (int)Math.Round(a * 255);
                    if (alpha == 0) continue;

                    // Unmix: solve C_src = a*C_out + (1-a)*background for C_out.
                    int r = Clamp((int)Math.Round((c.R - (1 - a) * br) / a));
                    int g = Clamp((int)Math.Round((c.G - (1 - a) * bg) / a));
                    int b = Clamp((int)Math.Round((c.B - (1 - a) * bb) / a));

                    colour.SetPixel(x, y, Color.FromArgb(alpha, r, g, b));
                    mono.SetPixel(x, y, Color.FromArgb(alpha, 255, 255, 255));

                    if (x < minX) minX = x; if (x > maxX) maxX = x;
                    if (y < minY) minY = y; if (y > maxY) maxY = y;
                }
            }

            if (maxX < 0) { colour.Dispose(); mono.Dispose(); return; }

            var crop = new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
            using (var colourCrop = colour.Clone(crop, PixelFormat.Format32bppArgb))
            using (var monoCrop = mono.Clone(crop, PixelFormat.Format32bppArgb))
            {
                colour.Dispose();
                mono.Dispose();
                WriteAll(resDir, colourCrop, monoCrop, contentFraction);
            }
        }
    }

    static void WriteAll(string resDir, Bitmap colour, Bitmap mono, double contentFraction)
    {
        string[] buckets = { "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi" };
        int[] sizes = { 108, 162, 216, 324, 432 };

        for (int i = 0; i < buckets.Length; i++)
        {
            string dir = Path.Combine(resDir, "mipmap-" + buckets[i]);
            Directory.CreateDirectory(dir);
            Render(colour, Path.Combine(dir, "ic_launcher_foreground.png"), sizes[i], contentFraction);
            Render(mono, Path.Combine(dir, "ic_launcher_monochrome.png"), sizes[i], contentFraction);

            // API 24-25 legacy icons: a rounded plate with a small margin so the
            // icon does not fill every pixel (lint's IconLauncherShape), and a
            // circular crop for round-mask launchers.
            string legacy = Path.Combine(dir, "ic_launcher.png");
            if (File.Exists(legacy))
                MakeRounded(legacy, legacy, sizes[i] / 2);
            if (File.Exists(legacy))
                MakeRound(legacy, Path.Combine(dir, "ic_launcher_round.png"), sizes[i] / 2);
        }
    }

    static Bitmap Load(string path)
    {
        using (var ms = new MemoryStream(File.ReadAllBytes(path)))
        using (var decoded = new Bitmap(Image.FromStream(ms)))
            return new Bitmap(decoded);
    }

    static void MakeRounded(string srcPath, string outPath, int size)
    {
        using (var src = Load(srcPath))
        using (var canvas = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(canvas))
        {
            g.Clear(Color.Transparent);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            using (var path = new GraphicsPath())
            {
                float r = size * 0.22f;
                float d = r * 2;
                path.AddArc(0, 0, d, d, 180, 90);
                path.AddArc(size - d, 0, d, d, 270, 90);
                path.AddArc(size - d, size - d, d, d, 0, 90);
                path.AddArc(0, size - d, d, d, 90, 90);
                path.CloseFigure();
                g.SetClip(path);
                g.DrawImage(src, new Rectangle(0, 0, size, size));
            }
            canvas.Save(outPath, ImageFormat.Png);
        }
    }

    static void MakeRound(string srcPath, string outPath, int size)
    {
        using (var src = Load(srcPath))
        using (var canvas = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(canvas))
        {
            g.Clear(Color.Transparent);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            using (var path = new GraphicsPath())
            {
                path.AddEllipse(0, 0, size - 1, size - 1);
                g.SetClip(path);
                g.DrawImage(src, new Rectangle(0, 0, size, size));
            }
            canvas.Save(outPath, ImageFormat.Png);
        }
    }

    static void Render(Bitmap art, string path, int size, double fraction)
    {
        using (var canvas = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(canvas))
        {
            g.Clear(Color.Transparent);
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.CompositingQuality = CompositingQuality.HighQuality;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;

            double box = size * fraction;
            double scale = Math.Min(box / art.Width, box / art.Height);
            int dw = (int)Math.Round(art.Width * scale);
            int dh = (int)Math.Round(art.Height * scale);
            int dx = (size - dw) / 2, dy = (size - dh) / 2;
            g.DrawImage(art, new Rectangle(dx, dy, dw, dh));

            canvas.Save(path, ImageFormat.Png);
        }
    }
}
"@

Add-Type -TypeDefinition $code -ReferencedAssemblies System.Drawing

$source = (Resolve-Path $Source).Path
$res = (Resolve-Path $ResDir).Path

[AdaptiveIcon]::Build($source, $res, $ContentFraction)

Get-ChildItem $res -Recurse -Filter "ic_launcher_*.png" |
    Where-Object { $_.DirectoryName -match 'mipmap-(mdpi|hdpi|xhdpi|xxhdpi|xxxhdpi)$' } |
    ForEach-Object { "{0}  {1} bytes" -f $_.FullName.Replace($res + '\', ''), $_.Length }
