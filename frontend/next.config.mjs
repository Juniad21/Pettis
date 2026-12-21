/** @type {import('next').NextConfig} */
const backend = process.env.BACKEND_INTERNAL_URL || 'http://localhost:8080';

/** The host photos are served from when Cloudinary is not used, for next/image. */
function mediaHostPattern() {
  try {
    const url = new URL(process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080');
    return [{ protocol: url.protocol.replace(':', ''), hostname: url.hostname, port: url.port, pathname: '/uploads/**' }];
  } catch {
    return [];
  }
}

const nextConfig = {
  reactStrictMode: true,
  images: {
    remotePatterns: [
      { protocol: 'https', hostname: 'res.cloudinary.com' },
      { protocol: 'https', hostname: 'cdn.jsdelivr.net' },
      ...mediaHostPattern(),
    ],
  },
  // Same-origin proxy so one public URL serves both the site and the API
  async rewrites() {
    return [
      { source: '/api/:path*', destination: `${backend}/api/:path*` },
      { source: '/uploads/:path*', destination: `${backend}/uploads/:path*` },
    ];
  },
};

export default nextConfig;
