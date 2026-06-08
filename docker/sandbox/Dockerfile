# Multi-stage build for size optimization and security
# Stage 1: Builder - for building and installing DAML SDK
FROM eclipse-temurin:21-jdk-jammy AS builder

# Version variables (must be provided via build args)
ARG DAML_SDK_VERSION
ENV DAML_SDK_VERSION=${DAML_SDK_VERSION}

# Install necessary dependencies for build
RUN apt-get update && \
    apt-get install -y curl git unzip libtinfo6 bash make maven && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

# Install DAML SDK
RUN set -eux; \
    curl https://get.digitalasset.com/install/install.sh | sh    

# Stage 2: Runtime - optimized final image
FROM eclipse-temurin:21-jre-jammy

# Configure environment variables
ENV PATH="/home/daml/.dpm/bin:${PATH}"

# Install only necessary dependencies for runtime
RUN apt-get update && \
    apt-get install -y curl libtinfo6 bash && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

RUN dpm install ${DAML_SDK_VERSION}

# Create non-root user for security
RUN groupadd -r daml && useradd -r -g daml -m -s /bin/bash daml

# Copy DAML SDK from builder stage
COPY --from=builder /root/.dpm /home/daml/.dpm
RUN chown -R daml:daml /home/daml/.dpm

# Set working directory
WORKDIR /app

# Create log directory with correct permissions
RUN mkdir -p /app/log && chown -R daml:daml /app

# Switch to non-root user
USER daml

# Optimized healthcheck
HEALTHCHECK --interval=30s --timeout=10s --start-period=30s --retries=3 \
    CMD dpm version > /dev/null 2>&1 || exit 1

# Default command
CMD ["dpm", "version"]