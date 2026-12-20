package com.resqnet.cloud.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sns.SnsClient;

@Configuration
@ConditionalOnProperty(prefix = "resqnet.aws", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AwsClientConfig {

    @Bean
    public Region awsRegion(AwsProperties props) {
        String regionName = (props.region() == null || props.region().isBlank()) ? "ap-south-1" : props.region();
        return Region.of(regionName);
    }

    @Bean
    public DynamoDbClient dynamoDbClient(Region region) {
        return DynamoDbClient.builder().region(region).build();
    }

    @Bean
    public S3Client s3Client(Region region) {
        return S3Client.builder().region(region).build();
    }

    @Bean
    public S3Presigner s3Presigner(Region region) {
        return S3Presigner.builder().region(region).build();
    }

    @Bean
    public SnsClient snsClient(Region region) {
        return SnsClient.builder().region(region).build();
    }

    @Bean
    public CloudWatchClient cloudWatchClient(Region region) {
        return CloudWatchClient.builder().region(region).build();
    }

    @Bean
    public CognitoIdentityProviderClient cognitoClient(Region region) {
        return CognitoIdentityProviderClient.builder().region(region).build();
    }
}
